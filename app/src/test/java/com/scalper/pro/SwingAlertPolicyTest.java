package com.scalper.pro;
import org.junit.Test;
import static org.junit.Assert.*;
public class SwingAlertPolicyTest {
 @Test public void routing(){assertEquals("long_entry",SwingAlertPolicy.entry("LONG"));assertEquals("short_entry",SwingAlertPolicy.entry("SHORT"));assertEquals("take_profit",SwingAlertPolicy.exit("고정익절"));assertEquals("stop_loss",SwingAlertPolicy.exit("ATR 초기손절"));assertEquals("emergency_exit",SwingAlertPolicy.exit("비상손절"));assertEquals("manual_exit",SwingAlertPolicy.exit("수동청산"));assertEquals("auto_exit",SwingAlertPolicy.exit("ATR 추적청산"));}
 @Test public void wallClock(){long hour=3600000L;long fault=14*hour+37*60000;assertFalse(SwingAlertPolicy.repeat(14*hour+59*60000,fault,14));assertTrue(SwingAlertPolicy.repeat(15*hour,fault,14));assertFalse(SwingAlertPolicy.repeat(15*hour+60000,fault,15));assertTrue(SwingAlertPolicy.repeat(16*hour,fault,15));assertEquals(15*hour,SwingAlertPolicy.nextCheck(15*hour-10000));}
 @Test public void progress(){assertEquals(1,SwingAlertPolicy.progress(74,80,true),.00001);assertEquals(.8,SwingAlertPolicy.progress(100,80,true),.00001);assertEquals(.8,SwingAlertPolicy.progress(80,100,false),.00001);assertEquals(1,SwingAlertPolicy.progress(112,100,false),.00001);}
}
