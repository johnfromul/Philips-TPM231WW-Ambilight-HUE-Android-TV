package local.tv.hue;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Log;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Mirror the private ring off the UI thread. Append only new bytes between rotations. */
final class DownloadsDiagnostics {
 private static final String PATH=Environment.DIRECTORY_DOWNLOADS+"/Ambilight+HUE/Diag/";
 private final Context context;
 private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
 private final AtomicBoolean scheduled=new AtomicBoolean();
 private final long[] inode=new long[Diagnostics.COUNT],written=new long[Diagnostics.COUNT];
 private final String[] destination=new String[Diagnostics.COUNT];
 private boolean reportedFailure;
 DownloadsDiagnostics(Context context){this.context=context.getApplicationContext();}
 void changed(){
  if(scheduled.compareAndSet(false,true))worker.schedule(this::publish,2,TimeUnit.SECONDS);
 }
 private void publish(){
  scheduled.set(false);
  try{
   // Publish oldest first. A rotation during copying schedules another pass.
   for(int slot=Diagnostics.COUNT-1;slot>=0;slot--){
    try(FileInputStream in=Diagnostics.open(slot)){
     if(in==null)continue;
     long id=android.system.Os.fstat(in.getFD()).st_ino;
     long size=in.getChannel().size();
     String name="ambilight-hue-diagnostics"+(slot==0?"":String.format(Locale.ROOT,"-%02d",slot))+".jsonl";
     if(Build.VERSION.SDK_INT<29)legacy(slot,name,in,id,size);
     else media(slot,name,in,id,size);
    }
   }
   reportedFailure=false;
  }catch(Exception error){
   if(!reportedFailure)Log.w("HueDiagnostics","diagnostic_download_failed "+error.getClass().getSimpleName());
   reportedFailure=true;
  }
 }
 private long offset(int slot,String target,long id,long size,long actual){
  return target.equals(destination[slot])&&inode[slot]==id&&written[slot]==actual&&actual<=size?actual:0;
 }
 private void copied(int slot,String target,long id,long size){
  destination[slot]=target;inode[slot]=id;written[slot]=size;
 }
 private static void copy(FileInputStream in,OutputStream out,long offset,long size)throws IOException{
  in.getChannel().position(offset);
  byte[] buffer=new byte[16384];
  while(offset<size){
   int n=in.read(buffer,0,(int)Math.min(buffer.length,size-offset));
   if(n<0)throw new EOFException();
   out.write(buffer,0,n);offset+=n;
  }
 }
 private void legacy(int slot,String name,FileInputStream in,long id,long size)throws IOException{
  File base=context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED
    ?Environment.getExternalStorageDirectory():context.getExternalFilesDir(null);
  if(base==null)throw new IOException("Storage unavailable");
  File dir=new File(base,PATH);
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Diagnostic folder unavailable");
  File target=new File(dir,name);
  String path=target.getPath();
  long start=offset(slot,path,id,size,target.length());
  if(start==size&&target.exists())return;
  if(start>0){
   try(FileOutputStream out=new FileOutputStream(target,true)){copy(in,out,start,size);}
  }else{
   android.util.AtomicFile file=new android.util.AtomicFile(target);
   FileOutputStream out=file.startWrite();
   try{copy(in,out,0,size);file.finishWrite(out);}
   catch(IOException e){file.failWrite(out);throw e;}
  }
  copied(slot,path,id,size);
 }
 private void media(int slot,String name,FileInputStream in,long id,long size)throws IOException{
  ContentResolver resolver=context.getContentResolver();
  SharedPreferences prefs=context.getSharedPreferences("diagnostics_downloads",0);
  String key=slot==0?"downloads_uri":"downloads_uri_"+slot;
  String saved=prefs.getString(key,"");
  if(!saved.isEmpty()){
   Uri uri=Uri.parse(saved);
   try{
    if(slot==0&&!PATH.equals(prefs.getString("downloads_path",""))){
     ContentValues move=new ContentValues();move.put(MediaStore.MediaColumns.RELATIVE_PATH,PATH);
     if(resolver.update(uri,move,null,null)!=1)throw new FileNotFoundException();
     prefs.edit().putString("downloads_path",PATH).apply();
    }
    write(resolver,uri,slot,in,id,size);
    return;
   }catch(FileNotFoundException|SecurityException stale){prefs.edit().remove(key).apply();}
  }
  ContentValues values=new ContentValues();
  values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
  values.put(MediaStore.MediaColumns.MIME_TYPE,"application/x-ndjson");
  values.put(MediaStore.MediaColumns.RELATIVE_PATH,PATH);
  values.put(MediaStore.MediaColumns.IS_PENDING,1);
  Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
  if(uri==null)throw new IOException("Download creation failed");
  boolean published=false;
  try{
   write(resolver,uri,slot,in,id,size);
   values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0);
   if(resolver.update(uri,values,null,null)!=1)throw new IOException("Download publication failed");
   SharedPreferences.Editor edit=prefs.edit().putString(key,uri.toString());
   if(slot==0)edit.putString("downloads_path",PATH);
   edit.apply();published=true;
  }finally{if(!published)resolver.delete(uri,null,null);}
 }
 private void write(ContentResolver resolver,Uri uri,int slot,FileInputStream in,long id,long size)throws IOException{
  String target=uri.toString();
  if(target.equals(destination[slot])&&inode[slot]==id&&written[slot]==size&&slot!=0)return;
  ParcelFileDescriptor fd=resolver.openFileDescriptor(uri,"rw");
  if(fd==null)throw new IOException("Download stream unavailable");
  try(FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd)){
   long start=offset(slot,target,id,size,out.getChannel().size());
   if(start!=size||start==0){
    out.getChannel().truncate(start);out.getChannel().position(start);
    copy(in,out,start,size);
   }
  }
  copied(slot,target,id,size);
 }
}
