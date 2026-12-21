package com.os4.musiccover;
import static com.os4.musiccover.VideoCoverPolicy.*;
import static com.os4.musiccover.VideoCoverPolicy.Scene.*;
import static org.junit.Assert.*;
import org.junit.Test;
public class VideoCoverPolicyTest {
 @Test public void dozeUsesWindowEvenWithNoScaleCallback(){
  assertEquals(HIDDEN,scene(true,false,false,false,false,false));
  assertEquals(HIDDEN,scene(true,false,false,true,true,false));
  assertEquals(HIDDEN,scene(true,false,true,false,true,true));
 }
 @Test public void wakeWaitsForUnscaledParent(){
  assertEquals(HIDDEN,scene(true,false,false,true,false,true));
  assertEquals(AWAKE,scene(true,false,false,true,false,false));
 }
 @Test public void unlockNeverDrawsOutsideKeyguard(){
  assertEquals(EXIT,scene(true,false,true,true,false,false));
  assertEquals(HIDDEN,scene(false,false,true,true,false,false));
  assertEquals(HIDDEN,scene(true,true,true,true,false,false));
 }
 @Test public void nativeMaterialHandoff(){
  for(int i=0;i<=1000;i++){
   float p=i/1000f, card=card(p), pill=pill(p);
   assertTrue(card>=0 && card<=1 && pill>=0 && pill<=1);
   assertTrue(1-(1-card)*(1-pill)>.98f);
  }
  assertEquals(0f,card(0),0f); assertEquals(1f,card(1),0f);
  assertEquals(1f,pill(0),0f); assertEquals(0f,pill(1),0f);
 }
 @Test public void oldDetachDoesNotClaimNewCover(){
  Object a=new Object(), b=new Object();
  assertFalse(owns(b,a));assertTrue(owns(b,b));assertFalse(owns(null,null));
 }
}
