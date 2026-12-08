from pathlib import Path
import subprocess, tempfile, unittest

ROOT = Path(__file__).resolve().parents[1]

class LegacySources(unittest.TestCase):
    def test_auto_manual_and_invalid_frames(self):
        stubs = {
            'android/content/Context.java': 'package android.content; public class Context {public SharedPreferences getSharedPreferences(String n,int m){return null;}}',
            'android/content/SharedPreferences.java': 'package android.content; public interface SharedPreferences {boolean getBoolean(String n,boolean b); String getString(String n,String d); SharedPreferences edit(); SharedPreferences putString(String n,String v); void apply();}',
            'android/os/Build.java': 'package android.os; public class Build {public static class VERSION {public static int SDK_INT=26;}}',
            'org/json/JSONObject.java': 'package org.json; public class JSONObject extends java.util.HashMap<String,Integer>{public boolean has(String k){return containsKey(k);} public int getInt(String k){return get(k);}public JSONObject getJSONObject(String k){return this;}}',
            'Harness.java': '''package local.tv.hue;
import android.content.Context;
import org.json.JSONObject;
class MainMenuFooter {static boolean qm161(){return false;}}
class AirCapability {static boolean available(Context c){return false;}}
class QrPairingActivity {static boolean hasQr(Context c){return false;}}
class Diagnostics {static void error(String a,String b,Exception e){} static void event(String a,String b,String c){}}
class DirectTvApiSource {static int[][][] zones(JSONObject o,int[] sizes){return null;}}
class TvApiClient {
 TvApiClient(Context c){} String getPower(){return "Off";} String getAmbilightPower(){return "On";} void limitOperationTime(long t){} void openMeasuredStream(){} void closeMeasuredStream(){}
 JSONObject getAmbilightTopology(){return null;} JSONObject readFrame(boolean p){return null;}
}
public class Harness {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  JointSpace.Sample m=new JointSpace.Sample(),p=new JointSpace.Sample();
  check(JointSpace.choose("auto",m,p)==null);
  p.frames=4;check("processed".equals(JointSpace.choose("auto",m,p)));
  check(JointSpace.choose("measured",m,p)==null);
  m.frames=4;check("measured".equals(JointSpace.choose("auto",m,p)));
  check("processed".equals(JointSpace.choose("auto",m,p,true)));
  check("measured".equals(JointSpace.choose("measured",m,p,true)));
  m.changes=1;check("measured".equals(JointSpace.choose("auto",m,p,true)));
  p.frames=0;check("measured".equals(JointSpace.choose("auto",m,p,true)));
  p.frames=4;m.changes=0;
  p.changes=2;check("processed".equals(JointSpace.choose("auto",m,p)));
  check("measured".equals(JointSpace.choose("measured",m,p)));
  m.changes=2;check("processed".equals(JointSpace.choose("processed",m,p)));
  JSONObject t=new JSONObject();t.put("left",6);t.put("top",10);t.put("right",6);
  check(java.util.Arrays.equals(JointSpace.topology(t),new int[]{6,10,6,0}));
  t.put("top",-1);try{JointSpace.topology(t);throw new AssertionError();}catch(java.io.IOException expected){}
  t.replaceAll((k,v)->0);try{JointSpace.topology(t);throw new AssertionError();}catch(java.io.IOException expected){}
 }
}'''
        }
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            for name, text in stubs.items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text)
            subprocess.run(['javac','-d',folder,ROOT/'src/local/tv/hue/JointSpace.java',*root.rglob('*.java')],check=True)
            subprocess.run(['java','-cp',folder,'local.tv.hue.Harness'],check=True)
