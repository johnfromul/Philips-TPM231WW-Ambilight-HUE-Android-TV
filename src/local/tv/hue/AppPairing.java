package local.tv.hue;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.UUID;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import org.json.JSONObject;

/** Completes QR or PIN authorization against the TV on which the app runs. */
final class AppPairing {
 private AppPairing(){}

 static void grant(Context context,String code)throws Exception{
  if(!code.matches("[0-9]{4}"))throw new IOException("Invalid TV QR challenge");
  String id=UUID.randomUUID().toString().replace("-","");
  JSONObject device=new JSONObject().put("device_name","Ambilight Hue Launcher")
      .put("auth_appId","local.tv.hue").put("auth_appName","Ambilight Hue control").put("id",id);
  byte[] body=new JSONObject().put("auth",new JSONObject().put("pin",code))
      .put("device",device).toString().getBytes(StandardCharsets.UTF_8);
  String[] fingerprint={null};
  JSONObject reply=post("grant_new",body,fingerprint);
  String password=reply.optString("auth_key");
  if(!"SUCCESS".equals(reply.optString("error_id"))||fingerprint[0]==null||!password.matches("[0-9a-fA-F]{64}"))
   throw new IOException("The TV rejected QR pairing");
  verifyAndSave(context,id,password,fingerprint[0],"qr");
 }

 static final class Challenge {
  final JSONObject device,reply;
  final String fingerprint;
  Challenge(JSONObject device,JSONObject reply,String fingerprint){
   this.device=device;this.reply=reply;this.fingerprint=fingerprint;
  }
  void grant(Context context,String pin)throws Exception{
   if(!pin.matches("[0-9]{4}"))throw new IOException("Invalid PIN format");
   String id=device.getString("id"),password=reply.getString("auth_key");
   Object timestamp=reply.get("timestamp");
   byte[] key=android.util.Base64.decode("JCqdN5AcnAHgJYseUn7ER5k3qgtemfUvMRghQpTfTZq7Cvv8EPQPqfz6dDxPQPSu4gKFPWkJGw32zyASgJkHwCjU",android.util.Base64.DEFAULT);
   javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA1");
   mac.init(new javax.crypto.spec.SecretKeySpec(key,"HmacSHA1"));
   String digest=TvApiClient.hex(mac.doFinal((timestamp.toString()+pin).getBytes(StandardCharsets.UTF_8)));
   String signature=android.util.Base64.encodeToString(digest.getBytes(StandardCharsets.US_ASCII),android.util.Base64.NO_WRAP);
   JSONObject auth=new JSONObject().put("auth_AppId","1").put("pin",pin)
       .put("auth_timestamp",timestamp).put("auth_signature",signature);
   TvApiClient client=new TvApiClient(context,"pin",id,password,fingerprint);
   client.limitOperationTime(12000);
   JSONObject result=client.grantPin(new JSONObject().put("device",device).put("auth",auth));
   if(!"SUCCESS".equals(result.optString("error_id")))throw new IOException("PIN rejected");
   verifyAndSave(context,id,password,fingerprint,"pin");
  }
 }

 static Challenge requestPin()throws Exception{
  JSONObject device=new JSONObject().put("device_name","Ambilight Hue Launcher")
      .put("device_os","Android").put("type","native").put("app_id","local.tv.hue")
      .put("app_name","Ambilight Hue control").put("id",UUID.randomUUID().toString().replace("-","").substring(0,16));
  JSONObject body=new JSONObject().put("device",device)
      .put("scope",new org.json.JSONArray().put("read").put("write").put("control"));
  String[] fingerprint={null};
  JSONObject reply=post("request",body.toString().getBytes(StandardCharsets.UTF_8),fingerprint);
  if(!"SUCCESS".equals(reply.optString("error_id"))||fingerprint[0]==null||reply.optString("auth_key").isEmpty())
   throw new IOException("TV did not issue a PIN challenge");
  return new Challenge(device,reply,fingerprint[0]);
 }

 private static JSONObject post(String path,byte[] body,String[] fingerprint)throws Exception{
  SSLContext ssl=SSLContext.getInstance("TLS");
  ssl.init(null,new X509TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{
    throw new CertificateException("Client certificates unsupported");
   }
   public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
    if(chain==null||chain.length==0)throw new CertificateException("Missing TV certificate");
    try{fingerprint[0]=TvApiClient.hex(MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded()));}
    catch(GeneralSecurityException e){throw new CertificateException(e);}
   }
  }},new SecureRandom());
  HttpsURLConnection connection=(HttpsURLConnection)new URL("https://127.0.0.1:1926/6/pair/"+path)
      .openConnection(java.net.Proxy.NO_PROXY);
  JSONObject reply;
  try{
   connection.setSSLSocketFactory(ssl.getSocketFactory());
   connection.setHostnameVerifier((host,session)->"127.0.0.1".equals(host));
   connection.setInstanceFollowRedirects(false);
   connection.setConnectTimeout(4000);
   connection.setReadTimeout(6000);
   connection.setRequestMethod("POST");
   connection.setDoOutput(true);
   connection.setRequestProperty("Content-Type","application/json");
   connection.setFixedLengthStreamingMode(body.length);
   try(OutputStream out=connection.getOutputStream()){out.write(body);}
   try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] buffer=new byte[2048];
    for(int n;(n=in.read(buffer))!=-1;){
     out.write(buffer,0,n);
     if(out.size()>65536)throw new IOException("Pairing response too large");
    }
    reply=new JSONObject(out.toString("UTF-8"));
   }
  }finally{connection.disconnect();}
  return reply;
 }

 private static void verifyAndSave(Context context,String id,String password,String fingerprint,String method)throws Exception{
  TvApiClient client=new TvApiClient(context,"pairing",id,password,fingerprint);
  client.limitOperationTime(8000);
  try{
   String power=client.getPower();
   if(!"On".equals(power)&&!"Off".equals(power))throw new IOException("Unknown native Hue state");
  }catch(Exception unavailable){
   if(!"pin".equals(method))throw unavailable;
   // TV authorization can work even if the built-in Hue service has no state yet.
   // Starting a stream still requires an explicit native Off response.
   Diagnostics.error("pairing","pin.native_power.unavailable",unavailable);
   client.limitOperationTime(8000);
   JointSpace.topology(client.getAmbilightTopology());
  }
  SharedPreferences settings=context.getSharedPreferences(TvApiClient.PREFS,0);
  if(!settings.edit().putString("method",method).putString("host","127.0.0.1").putString("user",id)
      .putString("password",password).putString("certificate",fingerprint).commit())
   throw new IOException("Could not store TV authorization");
 }
}
