package local.tv.hue;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.util.Log;
import org.json.JSONObject;
import java.io.*;
import java.util.UUID;

/** Only fixed event fields, exception types and stack frames: never raw API data. */
final class Diagnostics {
 private static final String TAG="HueDiagnostics";
 static final int LIMIT=1024*1024, COUNT=10;
 static synchronized FileInputStream open(int slot)throws IOException{
  File f=file(slot);
  return f.isFile()?new FileInputStream(f):null;
 }
 private static File file(int slot){return new File(directory,slot==0?"current.jsonl":"previous-"+slot+".jsonl");}
 private static File directory;
 private static DownloadsDiagnostics downloads;
 static synchronized void init(Context c) {
  directory=new File(c.getFilesDir(),"diagnostics");directory.mkdirs();
  if(downloads==null)downloads=new DownloadsDiagnostics(c);
 }
 static String id(){return UUID.randomUUID().toString().substring(0,8);}
 static synchronized void event(String id,String stage,String detail) {
  try {
   JSONObject row=new JSONObject();
   row.put("time_ms",System.currentTimeMillis());row.put("elapsed_ms",SystemClock.elapsedRealtime());
   row.put("id",id);row.put("stage",stage);row.put("detail",detail);
   String line=row.toString();Log.i(TAG,line);
   if(directory==null)return;
   byte[] bytes=(line+"\n").getBytes("UTF-8");
   if(bytes.length>LIMIT)throw new IOException("Oversized diagnostic event");
   File current=file(0);
   if(current.length()+bytes.length>LIMIT){
    File oldest=file(COUNT-1);
    if(oldest.exists()&&!oldest.delete())throw new IOException("Cannot expire log");
    for(int i=COUNT-2;i>=0;i--){
     File from=file(i);
     if(from.exists()&&!from.renameTo(file(i+1)))throw new IOException("Cannot rotate log");
    }
   }
   try(FileOutputStream out=new FileOutputStream(current,true)){out.write(bytes);}
   downloads.changed();
  }catch(Exception ignored){Log.w(TAG,"diagnostic_storage_failed");}
 }
 static void error(String id,String stage,Throwable error) {
  // Throwable messages can contain credentials, URLs or response bodies; omit them.
  java.util.IdentityHashMap<Throwable,Boolean> seen=new java.util.IdentityHashMap<>();
  for(int depth=0;error!=null&&depth<8&&!seen.containsKey(error);depth++,error=error.getCause()){
   seen.put(error,true);StringBuilder frames=new StringBuilder();
   StackTraceElement[] stack=error.getStackTrace();
   for(int i=0;i<Math.min(stack.length,24);i++)frames.append(stack[i].toString()).append("; ");
   String kind=error instanceof java.net.SocketTimeoutException?"timeout":error instanceof javax.net.ssl.SSLException?"tls":error instanceof java.net.ConnectException?"connect":error instanceof java.io.EOFException?"connection_closed":error instanceof SecurityException?"permission":"other";
   event(id,stage,"cause="+depth+" type="+error.getClass().getName()+" category="+kind+" errno="+(error instanceof android.system.ErrnoException?((android.system.ErrnoException)error).errno:0)+" frames="+frames);
  }
 }
 static void network(Context c,String id) {
  try {
   ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
   NetworkCapabilities n=cm.getNetworkCapabilities(cm.getActiveNetwork());
   event(id,"network",n==null?"active=false":"active=true ethernet="+n.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)+" wifi="+n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)+" vpn="+n.hasTransport(NetworkCapabilities.TRANSPORT_VPN)+" validated="+n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
  }catch(Exception e){error(id,"network.error",e);}
 }
 static synchronized String export() throws IOException {
  if(directory==null)return "";
  // Keep the provider reply small enough for Binder. Downloads holds the full history.
  int remaining=192*1024;
  java.util.LinkedList<String> parts=new java.util.LinkedList<>();
  for(int i=0;i<COUNT&&remaining>0;i++){
   File f=file(i);if(!f.isFile())continue;
   try(RandomAccessFile in=new RandomAccessFile(f,"r")){
    int size=(int)Math.min(in.length(),remaining);
    long start=in.length()-size;
    boolean partial=false;
    if(start>0){in.seek(start-1);partial=in.read()!='\n';}
    in.seek(start);
    byte[] bytes=new byte[size];in.readFully(bytes);remaining-=size;
    int offset=0;
    if(partial)while(offset<size&&bytes[offset++]!='\n'){}
    parts.addFirst(new String(bytes,offset,size-offset,"UTF-8"));
   }
  }
  return String.join("",parts);
 }
}
