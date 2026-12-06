package com.payroll;
import java.math.*;
public final class PayrollMath {
 private PayrollMath(){}
 public static BigDecimal earnedBase(BigDecimal base,int working,int present){
  if(base.signum()<0 || working<=0 || present<0 || present>working) throw new IllegalArgumentException("Invalid attendance or salary");
  return base.multiply(BigDecimal.valueOf(present)).divide(BigDecimal.valueOf(working),2,RoundingMode.HALF_UP);
 }
 public static BigDecimal gross(BigDecimal base,int working,int present,BigDecimal allowance){return earnedBase(base,working,present).add(allowance);}
 public static BigDecimal net(BigDecimal gross,BigDecimal deduction){return gross.subtract(deduction);}
}
