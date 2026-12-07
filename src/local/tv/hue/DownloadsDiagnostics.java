package local.tv.hue;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Publishes the bounded private diagnostic history without blocking callers on MediaStore. */
final class DownloadsDiagnostics {
 private static final String NAME="ambilight-hue-diagnostics.jsonl";
 private static final String PATH=Environment.DIRECTORY_DOWNLOADS+"/Ambilight+HUE/Diag/";
 private static final String URI_KEY="downloads_uri";
 private final Context context;
 private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
 private final AtomicBoolean scheduled=new AtomicBoolean();
 private boolean reportedFailure;

 DownloadsDiagnostics(Context context){this.context=context.getApplicationContext();}

 void changed(){
  if(scheduled.compareAndSet(false,true)){
   worker.schedule(this::publish,2,TimeUnit.SECONDS);
  }
 }

 private void publish(){
  // Events arriving after this point schedule the next snapshot.
  scheduled.set(false);
  try{
   byte[] snapshot=Diagnostics.export().getBytes(StandardCharsets.UTF_8);
   if(snapshot.length==0)return;
   if(Build.VERSION.SDK_INT<29){
    java.io.File base=context.getExternalFilesDir(null);
    if(context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED)
     base=Environment.getExternalStorageDirectory();
    if(base==null)throw new IOException("Storage unavailable");
    java.io.File dir=new java.io.File(base,PATH);
    if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Diagnostic folder unavailable");
    android.util.AtomicFile target=new android.util.AtomicFile(new java.io.File(dir,NAME));
    java.io.FileOutputStream stream=target.startWrite();
    try{stream.write(snapshot);target.finishWrite(stream);}
    catch(IOException e){target.failWrite(stream);throw e;}
    reportedFailure=false;
    return;
   }
   ContentResolver resolver=context.getContentResolver();
   SharedPreferences prefs=context.getSharedPreferences("diagnostics_downloads",Context.MODE_PRIVATE);
   String saved=prefs.getString(URI_KEY,"");
   if(!saved.isEmpty()){
    try{
     Uri existing=Uri.parse(saved);
     if(!PATH.equals(prefs.getString("downloads_path",""))){
      ContentValues destination=new ContentValues();destination.put(MediaStore.MediaColumns.RELATIVE_PATH,PATH);
      if(resolver.update(existing,destination,null,null)!=1)throw new IOException("Diagnostic move failed");
      prefs.edit().putString("downloads_path",PATH).apply();
     }
     write(resolver,existing,snapshot);
     reportedFailure=false;
     return;
    }catch(FileNotFoundException|SecurityException stale){
     prefs.edit().remove(URI_KEY).apply();
    }
   }
   ContentValues values=new ContentValues();
   values.put(MediaStore.MediaColumns.DISPLAY_NAME,NAME);
   values.put(MediaStore.MediaColumns.MIME_TYPE,"application/x-ndjson");
   values.put(MediaStore.MediaColumns.RELATIVE_PATH,PATH);
   values.put(MediaStore.MediaColumns.IS_PENDING,1);
   Uri file=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
   if(file==null)throw new IOException("Download creation failed");
   boolean published=false;
   try{
    write(resolver,file,snapshot);
    values.clear();
    values.put(MediaStore.MediaColumns.IS_PENDING,0);
    if(resolver.update(file,values,null,null)!=1)throw new IOException("Download publication failed");
    prefs.edit().putString(URI_KEY,file.toString()).putString("downloads_path",PATH).apply();
    published=true;
   }finally{
    if(!published)resolver.delete(file,null,null);
   }
   reportedFailure=false;
  }catch(IOException|RuntimeException error){
   if(!reportedFailure)Log.w("HueDiagnostics","diagnostic_download_failed "+error.getClass().getSimpleName());
   reportedFailure=true;
  }
 }

 private static void write(ContentResolver resolver,Uri file,byte[] data)throws IOException{
  try(OutputStream stream=resolver.openOutputStream(file,"rwt")){
   if(stream==null)throw new IOException("Download stream unavailable");
   stream.write(data);
  }
 }
}
