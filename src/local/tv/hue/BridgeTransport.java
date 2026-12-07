package local.tv.hue;
import android.app.*;import android.content.*;import android.os.*;import java.net.*;import java.security.*;import java.security.cert.*;import java.util.*;import java.util.concurrent.*;import javax.net.ssl.*;import org.json.JSONObject;

/** Per-session HTTPS preference; explicit first-use certificate trust before credentials. */
final class BridgeTransport {
 private final boolean requireHttps; private final Context context;private final Activity activity;private final SharedPreferences trust;
 private final Map<String,String> schemes=new HashMap<>(),observed=new HashMap<>();private final Set<String> legacyVerified=new HashSet<>();
 BridgeTransport(Context c){this(c,false);}
 BridgeTransport(Context c,boolean requireHttps){this.requireHttps=requireHttps;context=c.getApplicationContext();activity=c instanceof Activity?(Activity)c:null;trust=c.getSharedPreferences("bridge_tls",0);}
 boolean requiresHttps(){return requireHttps;}
 private String scheme(String host)throws Exception{
  if(requireHttps||!trust.getString(host,"").isEmpty())return "https";
  if(schemes.containsKey(host))return schemes.get(host);
  try(Socket socket=new Socket()){try{socket.connect(new InetSocketAddress(host,443),2000);}catch(ConnectException|SocketTimeoutException e){schemes.put(host,"http");return "http";}}
  schemes.put(host,"https");return "https";
 }
 private static String digest(X509Certificate cert)throws Exception{return TvApiClient.hex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));}
 HttpURLConnection open(String host,String path)throws Exception{
  if(!host.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new java.io.IOException("Invalid IPv4 address");
  String scheme=scheme(host);boolean publicConfig="/api/config".equals(path);
  if("http".equals(scheme)&&!publicConfig&&!legacyVerified.contains(host))throw new java.io.IOException("Legacy HTTP not verified as Bridge V2");
  if("https".equals(scheme)&&!publicConfig)confirm(host);
  HttpURLConnection raw="https".equals(scheme)
      ?openHttps(host,path,trust.getString(host,observed.getOrDefault(host,"")),publicConfig,true)
      :(HttpURLConnection)new URL("http://"+host+path).openConnection();
  configure(raw);
  Diagnostics.event("bridge","transport.selected","scheme="+scheme);
  return raw;
 }

 private static void configure(HttpURLConnection connection){
  connection.setConnectTimeout(6000);
  connection.setReadTimeout(10000);
  connection.setInstanceFollowRedirects(false);
 }

 HttpsURLConnection probeReplacement(String host,BridgeTlsPolicy.CertificateChanged change)throws Exception{
  if(!change.previous.equals(trust.getString(host,"")))throw new java.io.IOException("Bridge trust changed during review");
  // A candidate pin may only be used for a credential-free GET to this exact URL.
  HttpsURLConnection probe=openHttps(host,"/api/config",change.replacement,true,false);
  configure(probe);
  return probe;
 }

 void approveReplacement(String host,BridgeTlsPolicy.CertificateChanged change)throws java.io.IOException{
  synchronized(BridgeTransport.class){
   if(!change.previous.equals(trust.getString(host,"")))throw new java.io.IOException("Bridge trust changed during review");
   if(!trust.edit().putString(host,change.replacement).commit())throw new java.io.IOException("Cannot save Bridge certificate");
  }
  observed.put(host,change.replacement);
 }

 private HttpsURLConnection openHttps(String host,String path,String expected,boolean publicConfig,
                                      boolean rememberObserved)throws Exception{
  HttpsURLConnection connection=(HttpsURLConnection)new URL("https://"+host+path).openConnection();
  SSLContext ssl=SSLContext.getInstance("TLS");
  String[] verified={null};
  ssl.init(null,new TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{
    throw new CertificateException("Client certificate unsupported");
   }
   public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
    if(chain==null||chain.length==0)throw new CertificateException("No Bridge certificate");
    chain[0].checkValidity();
    String fingerprint;
    try{fingerprint=digest(chain[0]);}
    catch(Exception e){throw new CertificateException(e);}
    try{BridgeTlsPolicy.verify(expected,fingerprint,publicConfig);}
    catch(BridgeTlsPolicy.CertificateChanged changed){
     changed.certificate=chain[0];
     throw changed;
    }
    verified[0]=fingerprint;
    if(rememberObserved)observed.put(host,fingerprint);
   }
  }},new SecureRandom());
  connection.setSSLSocketFactory(ssl.getSocketFactory());
  connection.setHostnameVerifier((h,session)->{
   try{return host.equals(h)&&digest((X509Certificate)session.getPeerCertificates()[0]).equals(verified[0]);}
   catch(Exception e){return false;}
  });
  return connection;
 }
 void publicConfig(String host,JSONObject info)throws Exception{if("http".equals(schemes.get(host))){if(!BridgeTlsPolicy.legacyModel(info.optString("modelid")))throw new java.io.IOException("HTTP fallback requires verified Bridge V2 model");legacyVerified.add(host);}}
 void confirm(String host)throws Exception{
  if(!trust.getString(host,"").isEmpty())return;String fp=observed.get(host);if(fp==null||fp.isEmpty())throw new java.io.IOException("Read Bridge identity before authentication");
  if(activity==null)throw new java.io.IOException("Bridge certificate approval requires setup");
  CompletableFuture<Boolean> answer=new CompletableFuture<>();new Handler(Looper.getMainLooper()).post(()->{if(activity.isFinishing()||activity.isDestroyed()){answer.complete(false);return;}new AlertDialog.Builder(activity).setTitle(TlsStrings.get(activity,"title")).setMessage(TlsStrings.get(activity,"help")+"\n\n"+host+"\nSHA-256:\n"+fp).setPositiveButton(TlsStrings.get(activity,"trust"),(d,w)->answer.complete(true)).setNegativeButton(Strings.get(activity,"cancel"),(d,w)->answer.complete(false)).setOnCancelListener(d->answer.complete(false)).show();});
  if(!answer.get(120,TimeUnit.SECONDS))throw new java.io.IOException("Bridge trust declined");if(!trust.edit().putString(host,fp).commit())throw new java.io.IOException("Cannot save certificate trust");
 }
}
