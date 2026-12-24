package demo.patangphone;

// Compare with the last delivered image. A 32 x 64 grid costs 8 KiB.
final class Changes {
 static final int W=32,H=64;
 static boolean changed(int[] before,int[] now){
  if(before==null)return true;
  int hits=0;
  for(int i=0;i<now.length;i++){
   int a=before[i], b=now[i];
   int diff=Math.abs((a&255)-(b&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a>>16&255)-(b>>16&255));
   if(diff>100 && ++hits>=50)return true;
  }
  return false;
 }
}
