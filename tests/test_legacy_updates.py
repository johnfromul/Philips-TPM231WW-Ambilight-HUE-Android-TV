from pathlib import Path
import subprocess, tempfile, unittest

ROOT=Path(__file__).resolve().parents[1]

class LegacyUpdateTests(unittest.TestCase):
 def test_return_notice_translations(self):
  import re
  source=(ROOT/'src/local/tv/hue/SetupStrings.java').read_text()
  line=next(row for row in source.splitlines() if 'TEXT.put("stable_old"' in row)
  translations=re.findall(r'"([^"]+)"',line)[1:]
  self.assertEqual(len(translations),6)
  for message in translations:
   self.assertEqual(message.count('%s'),1)

 def test_channels_versions_and_integrity(self):
  with tempfile.TemporaryDirectory() as tmp:
   harness=Path(tmp)/'Harness.java'
   harness.write_text(r'''package local.tv.hue;
import java.io.*;
import java.nio.file.*;
public class Harness {
 static String sha="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
 static String feed="format=legacy-support-v1\nstable.version=none\nbeta.version=1.15-legacy4\nbeta.code=98\nbeta.sha256="+sha+"\n";
 static LegacyUpdates select(String data,boolean beta,int code)throws Exception{
  return LegacyUpdates.select(new ByteArrayInputStream(data.getBytes("UTF-8")),beta,code);
 }
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  check(select(feed,false,97)==null);
  LegacyUpdates item=select(feed,true,97);
  check(item.url().endsWith("/legacy-support/release/Ambilight-Hue-1.15-legacy4.apk"));
  check(item.matches("1.15-legacy4",98,97));
  check(!item.matches("1.15-legacy3",98,97)&&!item.matches(item.version,99,97)&&!item.matches(item.version,98,98));
  check(select(feed,true,98)==null&&select(feed,true,99)==null);
  String stable=feed.replace("stable.version=none","stable.version=1.16-legacy\nstable.code=110\nstable.sha256="+sha);
  check(select(stable,false,111)==null && select(stable,false,0).code==110);
  check(select(stable,false,97).code==110&&select(stable,true,97).code==110);
  check(select(stable.replace("110","96"),true,97).code==98);
  for(String bad:new String[]{feed.replace("1.15-legacy4","1.15-test26"),feed.replace(sha,"bad"),feed.replace("98","-1"),"html"}){
   try{select(bad,true,97);throw new AssertionError("accepted invalid feed");}catch(IOException expected){}
  }
  File apk=new File(args[0]);Files.write(apk.toPath(),"abc".getBytes());item.verify(apk);
  Files.write(apk.toPath(),"abd".getBytes());
  try{item.verify(apk);throw new AssertionError("accepted damaged APK");}catch(IOException expected){}
 }
}''')
   subprocess.run(['javac','-d',tmp,str(ROOT/'src/local/tv/hue/LegacyUpdates.java'),str(harness)],check=True)
   subprocess.run(['java','-cp',tmp,'local.tv.hue.Harness',str(Path(tmp)/'sample')],check=True)
