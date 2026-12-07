import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
HARNESS = r"""
package local.tv.hue;
import java.util.*;
public class CalibrationPreviewHarness {
 static void check(boolean value){if(!value)throw new AssertionError();}
 static void pixel(int[] value,int... expected){check(Arrays.equals(value,expected));}
 static CalibrationPreview preview(Map<Integer,int[]> selected,int color,int correction){
  return new CalibrationPreview("op","session-a","001788112233",12,color,correction,selected);
 }
 public static void main(String[] args){
  Map<Integer,int[]> selection=new LinkedHashMap<>();
  int[] gains={50,125,150};selection.put(7,gains);
  CalibrationPreview first=preview(selection,0xff804020,ColorAdjustments.GENERAL);
  gains[0]=150;selection.clear();
  int[] rgb={1,2,3};
  first.apply(7,rgb);pixel(rgb,16448,20560,12336);
  first.apply(8,rgb);pixel(rgb,0,0,0);
  check(first.matches("001788112233","session-a")&&!first.matches("001788112233","session-b"));
  check(!first.matches("001788abcdef","session-a"));
  Map<Integer,int[]> all=new LinkedHashMap<>();
  all.put(7,new int[]{50,100,100});all.put(8,new int[]{100,50,100});
  CalibrationPreview second=preview(all,0xffffffff,ColorAdjustments.GENERAL);
  second.apply(7,rgb);pixel(rgb,32767,65535,65535);
  second.apply(8,rgb);pixel(rgb,65535,32767,65535);
  CalibrationPreview red=preview(Collections.singletonMap(7,new int[]{150,150,50}),0xffff0000,ColorAdjustments.GENERAL);
  red.apply(7,rgb);pixel(rgb,65535,0,0);

  // An old exact shade used to mask an RGB change in the general test.
  Map<Integer,int[]> saved=new LinkedHashMap<>();
  saved.put(ColorAdjustments.GENERAL,new int[]{50,100,100});
  saved.put(0xffffff,new int[]{100,100,100});
  int[] previous={65535,65535,65535};ColorAdjustments.apply(previous,saved);pixel(previous,65535,65535,65535);
  CalibrationPreview general=preview(Collections.singletonMap(7,saved.get(ColorAdjustments.GENERAL)),0xffffffff,ColorAdjustments.GENERAL);
  general.apply(7,rgb);pixel(rgb,32767,65535,65535);
  CalibrationPreview custom=preview(Collections.singletonMap(7,saved.get(0xffffff)),0xffffffff,0xffffff);
  custom.apply(7,rgb);pixel(rgb,65535,65535,65535);

  int[][] pixels=new int[10][3];
  second.apply(7,pixels[0]);second.apply(9,pixels[1]);
  EntertainmentMapping.Entry[] mapping={new EntertainmentMapping.Entry(4,1,6),new EntertainmentMapping.Entry(12,2,10)};
  HueStreamV2Frame.Channel[] channels=EntertainmentMapping.channels(mapping,pixels);
  check(channels[0].id==4&&channels[0].red==19660&&channels[0].green==39321);
  check(channels[1].id==12&&channels[1].red==0&&channels[1].green==0&&channels[1].blue==0);
  byte[] frame=HueStreamV2Frame.encode("11111111-1111-1111-1111-111111111111",3,channels);
  check(frame[52]==4&&((frame[53]&255)*256+(frame[54]&255))==19660&&frame[59]==12);
  for(int i=60;i<66;i++)check(frame[i]==0);
  check(first.detail().contains("selected_light=7")&&first.detail().contains("preview_seq=12"));
  System.out.println("ok");
 }
}
"""


class CalibrationPreviewTests(unittest.TestCase):
    def test_live_gain_selection_session_and_entertainment_payload(self):
        with tempfile.TemporaryDirectory() as tmp:
            harness = Path(tmp) / "CalibrationPreviewHarness.java"
            harness.write_text(HARNESS)
            files = ["CalibrationPreview.java", "ColorAdjustments.java",
                     "EntertainmentMapping.java", "HueStreamV2Frame.java"]
            subprocess.run(["javac", "-d", tmp,
                            *[str(ROOT / "src/local/tv/hue" / file) for file in files],
                            str(harness)], check=True)
            result = subprocess.run(["java", "-cp", tmp, "local.tv.hue.CalibrationPreviewHarness"],
                                    check=True, capture_output=True, text=True)
            self.assertEqual(result.stdout.strip(), "ok")
