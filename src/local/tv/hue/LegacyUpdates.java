package local.tv.hue;

import java.io.*;
import java.security.MessageDigest;
import java.util.Properties;

/** The Android version code determines upgrade order, including across beta/stable releases. */
final class LegacyUpdates {
 static final String BASE="https://raw.githubusercontent.com/johnfromul/Philips-TPM231WW-Ambilight-HUE-Android-TV/legacy-support/release/";
 final String version,sha256,channel;
 final int code;
 private LegacyUpdates(Properties p,String channel)throws IOException{
  this.channel=channel;
  version=p.getProperty(channel+".version","");
  sha256=p.getProperty(channel+".sha256","");
  try{code=Integer.parseInt(p.getProperty(channel+".code",""));}
  catch(NumberFormatException e){throw new IOException("Invalid version code",e);}
  if(code<=0||!version.matches("[0-9]+(\\.[0-9]+)+-legacy[0-9]*")||!sha256.matches("[a-f0-9]{64}"))
   throw new IOException("Invalid Legacy update entry");
 }
 String url(){return BASE+"Ambilight-Hue-"+version+".apk";}
 static LegacyUpdates select(InputStream stream,boolean beta,long installed)throws IOException{
  Properties p=new Properties();p.load(stream);
  if(!"legacy-support-v1".equals(p.getProperty("format")))throw new IOException("Unknown update index");
  LegacyUpdates best=null;
  for(String channel:new String[]{"stable","beta"}){
   if("beta".equals(channel)&&!beta)continue;
   if("none".equals(p.getProperty(channel+".version")))continue;
   LegacyUpdates item=new LegacyUpdates(p,channel);
   if(item.code>installed&&(best==null||item.code>best.code))best=item;
  }
  return best;
 }
 boolean matches(String name,long candidate,long installed){
  return version.equals(name)&&candidate==code&&candidate>installed;
 }
 void verify(File file)throws Exception{
  MessageDigest digest=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new FileInputStream(file)){
   byte[] buffer=new byte[32768];int n;
   while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);
  }
  StringBuilder hex=new StringBuilder();
  for(byte b:digest.digest())hex.append(Integer.toHexString((b&255)|256).substring(1));
  if(!sha256.equals(hex.toString()))throw new IOException("APK checksum mismatch");
 }
}
