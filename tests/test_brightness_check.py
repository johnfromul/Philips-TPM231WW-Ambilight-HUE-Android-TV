import subprocess
import tempfile
import unittest
from pathlib import Path


class BrightnessTests(unittest.TestCase):
    def test_retry_and_safety(self):
        source = Path(__file__).resolve().parents[1] / 'src/local/tv/hue/BrightnessCheck.java'
        with tempfile.TemporaryDirectory() as tmp:
            harness = Path(tmp) / 'Harness.java'
            harness.write_text('''package local.tv.hue;
import java.util.*;
class Diagnostics {
 static String last;
 static void event(String tag,String name,String message){last=message;}
}
public class Harness {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception {
  List<Integer> waits=new ArrayList<>();
  String snapshot=BrightnessCheck.retry(n->{
   BrightnessCheck.verify(20,n,n==1?-1:n==2?10:127,50);
   return "fresh"+n;
  },waits::add);
  check(snapshot.equals("fresh3")&&waits.equals(Arrays.asList(350,700)));
  check(Diagnostics.last.contains("light=20 attempt=3 v1_bri=127 v2_percent=50"));
  waits.clear();
  try{
   BrightnessCheck.retry(n->{BrightnessCheck.verify(4,n,127,50.81);return "bad";},waits::add);
   throw new AssertionError();
  }catch(BrightnessCheck.Mismatch expected){}
  check(waits.equals(Arrays.asList(350,700,1200))&&Diagnostics.last.contains("attempt=4"));
  waits.clear();
  BrightnessCheck.verify(4,1,127,50.79);
  try{BrightnessCheck.retry(n->{throw new java.io.IOException("offline");},waits::add);throw new AssertionError();}
  catch(java.io.IOException expected){check(waits.isEmpty());}
  try{BrightnessCheck.retry(n->{throw new BrightnessCheck.Mismatch();},ms->{throw new InterruptedException();});throw new AssertionError();}
  catch(InterruptedException expected){}
 }
}''')
            subprocess.run(['javac', '-d', tmp, str(source), str(harness)], check=True)
            subprocess.run(['java', '-cp', tmp, 'local.tv.hue.Harness'], check=True)
