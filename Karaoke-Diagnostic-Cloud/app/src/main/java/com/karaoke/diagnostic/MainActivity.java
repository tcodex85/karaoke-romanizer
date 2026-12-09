package com.karaoke.diagnostic;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
    private TextView report;
    private ImageView preview;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        public void run() { update(); ui.postDelayed(this, 500); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(48,24,48,24);
        scroll.addView(root); setContentView(scroll);
        report = new TextView(this); report.setTextSize(18); root.addView(report);
        Button start = new Button(this); start.setText("Start delayed screenshot test (15 seconds)"); root.addView(start);
        start.setOnClickListener(v -> {
            if (CaptureService.running) return;
            try { startActivityForResult(((MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 9); }
            catch (Exception e) { CaptureService.status = e.toString(); update(); }
        });
        Button stop = new Button(this); stop.setText("Stop capture / cancel test"); root.addView(stop);
        stop.setOnClickListener(v -> { stopService(new Intent(this,CaptureService.class)); update(); });
        Button clear = new Button(this); clear.setText("Clear screenshot"); root.addView(clear);
        clear.setOnClickListener(v -> { CaptureService.frame = null; update(); });
        preview = new ImageView(this); preview.setAdjustViewBounds(true); root.addView(preview);
    }
    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
    private void update() {
        StringBuilder s = new StringBuilder("Karaoke Diagnostic 0.2 — capture only\nAndroid " + Build.VERSION.RELEASE + " / API " + Build.VERSION.SDK_INT + "\n" + CaptureService.status + "\n");
        for (Display d : ((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplays()) {
            DisplayMetrics m = new DisplayMetrics(); d.getRealMetrics(m);
            s.append(d.getName()+" "+m.widthPixels+"x"+m.heightPixels+"\n");
        }
        report.setText(s); preview.setImageBitmap(CaptureService.frame);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request != 9) return;
        if (result != RESULT_OK || data == null) { CaptureService.status="Consent denied or cancelled"; update(); return; }
        Intent i = new Intent(this,CaptureService.class); i.putExtra("consent",data);
        try { startForegroundService(i); CaptureService.status="Starting test. Use normal Back to return to karaoke within 15 seconds."; }
        catch (Exception e) { CaptureService.status=e.toString(); }
        update();
    }
    public static class CaptureService extends Service {
        static volatile Bitmap frame;
        static volatile String status="Ready. No overlay; one delayed screenshot; stored in RAM only.";
        static volatile boolean running;
        private final Handler h = new Handler(Looper.getMainLooper());
        private MediaProjection projection;
        private VirtualDisplay display;
        private ImageReader reader;
        private boolean finished, armed;
        private final MediaProjection.Callback callback = new MediaProjection.Callback() {
            @Override public void onStop() { finish("Capture revoked by Android"); }
        };
        @Override public IBinder onBind(Intent i) { return null; }
        @Override public int onStartCommand(Intent i,int flags,int id) {
            if(running) return START_NOT_STICKY;
            running=true; frame=null;
            try {
                NotificationManager nm=getSystemService(NotificationManager.class);
                nm.createNotificationChannel(new NotificationChannel("capture","Temporary capture",NotificationManager.IMPORTANCE_LOW));
                startForeground(21,new Notification.Builder(this,"capture").setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("Karaoke diagnostic capture").setContentText("Temporary test; stops automatically").build());
                Intent consent=i==null?null:i.getParcelableExtra("consent");
                if(consent==null) { finish("No consent token"); return START_NOT_STICKY; }
                projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,consent);
                if(projection==null) { finish("Projection unavailable"); return START_NOT_STICKY; }
                projection.registerCallback(callback,h);
                status="Consent granted. Return to karaoke using normal Back. Screenshot in 15 seconds.";
                h.postDelayed(this::begin,15000);
                h.postDelayed(()->finish("Timed out: no image received"),20000);
            } catch(Exception e) { finish("Capture error: "+e); }
            return START_NOT_STICKY;
        }
        private void begin() {
            if(finished)return;
            try {
                DisplayMetrics m=new DisplayMetrics(); getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
                reader=ImageReader.newInstance(m.widthPixels,m.heightPixels,PixelFormat.RGBA_8888,2);
                reader.setOnImageAvailableListener(r -> {
                    if(finished || armed)return;
                    try(Image image=r.acquireLatestImage()) {
                        if(image==null)return;
                        armed=true;
                        Image.Plane p=image.getPlanes()[0];
                        Bitmap padded=Bitmap.createBitmap(p.getRowStride()/p.getPixelStride(),image.getHeight(),Bitmap.Config.ARGB_8888);
                        padded.copyPixelsFromBuffer(p.getBuffer());
                        frame=Bitmap.createBitmap(padded,0,0,image.getWidth(),image.getHeight());
                        if(frame!=padded)padded.recycle();
                    } catch(Exception e) { finish("Frame error: "+e); return; }
                    finish("One screenshot captured. Inspect preview: lyrics, menu, or black video?");
                },h);
                display=projection.createVirtualDisplay("KaraokeCapture",m.widthPixels,m.heightPixels,m.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,h);
                if(display==null)finish("Virtual display unavailable");
            } catch(Exception e) { finish("Display error: "+e); }
        }
        private void finish(String message) {
            if(finished)return;
            finished=true; status=message; h.removeCallbacksAndMessages(null);
            if(display!=null){display.release();display=null;}
            if(reader!=null){reader.close();reader=null;}
            if(projection!=null){projection.unregisterCallback(callback);projection.stop();projection=null;}
            running=false; stopForeground(true); stopSelf();
        }
        @Override public void onDestroy(){finish("Capture cancelled");super.onDestroy();}
    }
}
