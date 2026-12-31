package com.quantlab.sb;
public final class QL103Test {
 static void check(boolean v,String message){if(!v)throw new AssertionError(message);}
 public static void main(String[] args){
  check(Math.abs(Lab103Risk.stop(1,100,2,.03)-98.5)<1e-9,"long cap");
  check(Math.abs(Lab103Risk.stop(-1,100,2,.03)-101.5)<1e-9,"short cap");
  check(Lab103Risk.hit(1,98.5,100,2,.03)&&Lab103Risk.hit(-1,101.5,100,2,.03),"boundary");
  check(!Lab103Risk.hit(1,98.51,100,2,.03),"not early");
  check(Lab103Risk.tighter(1,90,98.5)==98.5&&Lab103Risk.tighter(-1,110,101.5)==101.5,"structural cap");
  double risk=Lab103Risk.estimatedLoss(100,98.5,1,2),m=Lab103Risk.sized(20,100,0,risk);
  check(m<20&&Math.abs(m*risk-.6)<1e-9,"risk sizing");
  check(Lab103Risk.sized(20,100,1.8,risk)==0,"aggregate guard");
  check(Lab103Risk.sized(20,100,1.7,risk)*risk<=.1000001,"remaining budget");
  check(Lab103Risk.cap(Double.NaN)==.03,"invalid cap");
  System.out.println("QL #103 risk protection and budget 9 checks PASS");
 }
}
