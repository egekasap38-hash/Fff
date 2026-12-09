package com.blackman.adai;
public final class RuleRegression {
 public static void main(String[] args){
  check(Rules.countdownSeconds("Skip ad in 10 seconds")==10,"countdown");
  check(Rules.countdownSeconds("00:00")==0,"zero");
  check(Rules.countdownSeconds("Skip ad in 00:09")==9,"clock");
  check(Rules.countdownSeconds("5 000 TL\n4.5\n10M downloads")==-1,"amounts");
  check(Rules.countdownSeconds("Close\n10M downloads")==-1,"download count");
  check(Rules.rewardWarning("You will not be rewarded after closing the window"),"reward warning");
  check(Rules.skipLabel("Reklamı Geç"),"Turkish skip");
  check(Rules.skipLabel("SKIP AD"),"skip ad OCR");
  check(Rules.skipLabel("geç"),"Turkish short skip");
  check(!Rules.skipLabel("Skip in 5 seconds"),"countdown not skip action");
  check(Rules.skipIconLabel("»"),"skip icon OCR");
  check(Rules.skipIconLabel("⏭"),"skip next OCR");
  check(!Rules.closeLabel("Install"),"CTA not close");
  System.out.println("Rule regressions passed");
 }
 static void check(boolean value,String name){if(!value)throw new AssertionError(name);}
}
