package com.karaoke.diagnostic;
import android.app.*; import android.os.*; import android.content.*; import android.graphics.PixelFormat; import android.view.*; import android.widget.*;
public class OverlayService extends Service {
 WindowManager wm; TextView view; Handler handler=new Handler();
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int f,int id){if(view!=null)return START_NOT_STICKY;try{wm=(WindowManager)getSystemService(WINDOW_SERVICE);view=new TextView(this);view.setText("KARAOKE OVERLAY TEST — Ni hao");view.setTextSize(22);view.setTextColor(-1);view.setBackgroundColor(0xdd111111);view.setPadding(16,8,16,8);WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT);p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;p.y=32;wm.addView(view,p);handler.postDelayed(()->stopSelf(),60000);}catch(Exception e){Toast.makeText(this,"Overlay failed: "+e.getMessage(),Toast.LENGTH_LONG).show();stopSelf();}return START_NOT_STICKY;}
 public void onDestroy(){handler.removeCallbacksAndMessages(null);if(view!=null&&wm!=null)try{wm.removeView(view);}catch(Exception ignored){}super.onDestroy();}
}
