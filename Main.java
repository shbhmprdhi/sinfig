package in.sinfig;

import android.app.*;
import android.os.*;
import android.content.*;
import android.hardware.*;
import android.telephony.*;
import android.net.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import java.io.*;
import java.net.*;
import java.util.Locale;

public class Main extends Activity implements SensorEventListener {
    final int ink=0xff142d28, green=0xff008954, mint=0xffe4f7ef, grey=0xff536c65;
    final int NA=Integer.MAX_VALUE;
    SensorManager sensors;
    TelephonyManager phone;
    SharedPreferences prefs;
    Dial dial;
    TextView network,pose,metrics,hint,best,guide;
    Button test;
    int heading,tilt,power=NA,quality=NA,noise=NA,anchor,elevation;
    long still,last;
    boolean ready,busy,active,registered,moved;
    String band="",result="";
    int startDir,startTilt;
    float[] matrix=new float[9];
    Radio radio=new Radio();
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    long now(){return SystemClock.elapsedRealtime();}
    int diff(int a,int b){return (a-b+540)%360-180;}
    String value(int n){return n==NA?"—":String.valueOf(n);}
    GradientDrawable round(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    TextView line(LinearLayout parent,String s,int size,int color){
        TextView t=new TextView(this);
        t.setText(s);t.setGravity(Gravity.CENTER);t.setTextSize(size);
        t.setTextColor(color);t.setPadding(0,dp(4),0,dp(4));
        parent.addView(t,-1,-2);return t;
    }
    Button button(LinearLayout parent,String s,int bg,int fg){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);
        b.setTextColor(fg);b.setBackground(round(bg,24));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(9);parent.addView(b,p);return b;
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getPreferences(0);
        sensors=getSystemService(SensorManager.class);
        phone=getSystemService(TelephonyManager.class);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getInsetsController().setSystemBarsAppearance(24,24);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(mint);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return w;
        });
        LinearLayout body=new LinearLayout(this);body.setOrientation(1);
        scroll.addView(body);
        body.setPadding(dp(14),dp(12),dp(14),dp(12));
        line(body,"Sinfig",30,ink).setTypeface(Typeface.DEFAULT_BOLD);
        network=line(body,"Waiting for signal",15,green);
        dial=new Dial();body.addView(dial,-1,Math.min(dp(324),getResources().getDisplayMetrics().widthPixels-dp(32)));
        pose=line(body,"Finding north…",19,ink);
        hint=line(body,"Rotate slowly and pause",14,grey);
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);
        card.setPadding(dp(16),dp(12),dp(16),dp(12));card.setBackground(round(Color.WHITE,30));
        body.addView(card,-1,-2);
        metrics=line(card,"",14,grey);
        best=line(card,"",19,ink);best.setTypeface(Typeface.DEFAULT_BOLD);
        guide=line(card,"",15,green);
        test=button(card,"Test download · 5 MB",green,Color.WHITE);
        test.setOnClickListener(v->download());
        button(card,"Clear saved angles",mint,green).setOnClickListener(v->{
            if(!busy){prefs.edit().clear().apply();result="";refresh();}
        });
        line(body,"Stay in one spot. The arrow points to your saved angle.\nTests use Cloudflare on the active mobile connection.",13,grey);
        setContentView(scroll);
    }
    protected void onResume(){
        super.onResume();active=true;ready=false;power=quality=noise=NA;band="";
        sensors.registerListener(this,sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR),SensorManager.SENSOR_DELAY_UI);
        try{phone.registerTelephonyCallback(getMainExecutor(),radio);registered=true;}
        catch(RuntimeException ex){band="Signal access unavailable";}
        tick.run();
    }
    protected void onPause(){
        active=false;moved=true;
        if(registered)phone.unregisterTelephonyCallback(radio);
        registered=false;sensors.unregisterListener(this);dial.removeCallbacks(tick);super.onPause();
    }
    Runnable tick=new Runnable(){public void run(){
        if(active){refresh();dial.postDelayed(this,500);}
    }};
    public void onAccuracyChanged(Sensor s,int a){}
    public void onSensorChanged(SensorEvent e){
        SensorManager.getRotationMatrixFromVector(matrix,e.values);
        heading=(360+(int)Math.round(Math.toDegrees(Math.atan2(-matrix[3],matrix[0]))))%360;
        tilt=(int)Math.round(Math.toDegrees(Math.atan2(matrix[7],matrix[8])));
        if(!ready||Math.abs(diff(heading,anchor))>5||Math.abs(diff(tilt,elevation))>5){
            still=now();anchor=heading;elevation=tilt;
        }
        if(busy&&(Math.abs(diff(heading,startDir))>7||Math.abs(diff(tilt,startTilt))>7))moved=true;
        ready=true;refresh();
    }
    class Radio extends TelephonyCallback implements TelephonyCallback.SignalStrengthsListener {
        public void onSignalStrengthsChanged(SignalStrength s){
            if(!active)return;
            power=quality=noise=NA;band="";
            for(CellSignalStrengthNr n:s.getCellSignalStrengths(CellSignalStrengthNr.class)){
                if(n.getSsRsrp()!=NA){
                    power=n.getSsRsrp();quality=n.getSsRsrq();noise=n.getSsSinr();band="5G NR";break;
                }
            }
            if(power==NA)for(CellSignalStrengthLte n:s.getCellSignalStrengths(CellSignalStrengthLte.class)){
                if(n.getRsrp()!=NA){power=n.getRsrp();quality=n.getRsrq();band="LTE";break;}
            }
            last=now();
            if(ready&&last-still>=1800&&power!=NA&&power>prefs.getInt(band,-200))
                save(band,power,heading,tilt);
            refresh();
        }
    }
    void save(String key,int score,int h,int t){
        prefs.edit().putInt(key,score).putInt(key+"h",h).putInt(key+"t",t).apply();
    }
    String speed(int x){return String.format(Locale.US,"%.1f Mbps",x/10.0);}
    String key(){return prefs.contains("speed")?"speed":band;}
    void refresh(){
        String k=key();
        int h=prefs.getInt(k+"h",0),t=prefs.getInt(k+"t",0);
        network.setText(power==NA?(band.isEmpty()?"Waiting for 5G or LTE":band):band+"   •   Updated "+(now()-last)/1000+"s ago");
        pose.setText(ready?heading+"° magnetic     ·     Tilt "+tilt+"°":"Waiting for orientation");
        hint.setText(busy?"Hold still while testing…":!result.isEmpty()?result:now()-still<1800?"Hold still for 2 seconds":"Waiting for the next radio report");
        metrics.setText("RSRQ  "+value(quality)+" dB       SINR  "+value(noise)+" dB");
        if(prefs.contains(k)){
            int n=prefs.getInt(k,0),dh=diff(h,heading),dt=diff(t,tilt);
            best.setText((k.equals("speed")?"Fastest  "+speed(n):"Best "+k+"  "+n+" dBm")+"\n"+h+"°   ·   Tilt "+t+"°");
            guide.setText(!ready?"":Math.abs(dh)>5?(dh>0?"Turn right ":"Turn left ")+Math.abs(dh)+"°":
                Math.abs(dt)>5?"Adjust tilt by "+(dt>0?"+":"")+dt+"°":"Aligned with saved angle");
        }else{best.setText("Find your best angle");guide.setText("Pause at each angle for a fresh reading");}
        test.setEnabled(!busy&&ready);test.setAlpha(test.isEnabled()?1f:.55f);
        dial.invalidate();
    }
    void download(){
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        Network net=cm.getActiveNetwork();
        NetworkCapabilities caps=cm.getNetworkCapabilities(net);
        if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
            result="Use mobile data with Wi-Fi and VPN off";refresh();return;
        }
        startDir=heading;startTilt=tilt;busy=true;moved=false;refresh();
        new Thread(()->{
            HttpURLConnection c=null;
            try{
                c=(HttpURLConnection)net.openConnection(new URL("https://speed.cloudflare.com/__down?bytes=5000000&n="+now()));
                c.setUseCaches(false);c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(6000);c.setReadTimeout(8000);
                c.setRequestProperty("Accept-Encoding","identity");
                if(c.getResponseCode()!=200)throw new IOException();
                byte[] buf=new byte[32768];int total=0;
                try(InputStream in=c.getInputStream()){
                    int r=in.read(buf);
                    if(r<=0)throw new IOException();
                    int first=r;total=r;long begin=System.nanoTime();
                    while(total<5000000&&(r=in.read(buf,0,Math.min(buf.length,5000000-total)))!=-1){
                        total+=r;if(System.nanoTime()-begin>30000000000L)throw new IOException();
                    }
                    if(total!=5000000)throw new IOException();
                    int score=(int)Math.round((total-first)*80000.0/Math.max(1,System.nanoTime()-begin));
                    runOnUiThread(()->{
                        busy=false;result=moved?"Angle changed · try again":"Last download  "+speed(score);
                        if(!moved&&score>prefs.getInt("speed",-1))save("speed",score,startDir,startTilt);
                        refresh();
                    });
                }
            }catch(IOException|RuntimeException ex){
                runOnUiThread(()->{busy=false;result="Download failed · try again";refresh();});
            }finally{if(c!=null)c.disconnect();}
        }).start();
    }
    class Dial extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Dial(){super(Main.this);}
        void label(Canvas c,String s,float y,int size,int color){
            p.setColor(color);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);
            c.drawText(s,0,y,p);
        }
        protected void onDraw(Canvas c){
            float scale=Math.min(getWidth(),getHeight())/320f;
            c.translate(getWidth()/2f,getHeight()/2f);c.scale(scale,scale);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);
            p.setColor(0xffb9e8d5);
            for(int r=66;r<=156;r+=30)c.drawCircle(0,0,r,p);
            c.save();c.rotate(-heading);
            for(int i=0;i<72;i++){
                p.setColor(i%9==0?ink:0xff8bbfae);p.setStrokeWidth(i%9==0?2:1);
                c.drawLine(0,-151,0,i%9==0?-140:-146,p);c.rotate(5);
            }
            c.restore();p.setStyle(Paint.Style.FILL);
            for(int i=0;i<4;i++){
                double a=Math.toRadians(i*90-heading);
                c.save();c.translate((float)Math.sin(a)*127,-(float)Math.cos(a)*127);
                label(c,"NESW".substring(i,i+1),5,14,i==0?green:grey);c.restore();
            }
            p.setColor(Color.WHITE);c.drawCircle(0,0,79,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xffc8eadc);c.drawCircle(0,0,82,p);
            if(power!=NA){
                p.setColor(power>=-95?green:power>=-110?0xffed991b:0xffe35849);
                c.drawArc(-82,-82,82,82,-90,360*Math.max(.02f,Math.min(1,(power+140)/65f)),false,p);
            }
            p.setStyle(Paint.Style.FILL);
            label(c,"RSRP",-29,12,grey);p.setFakeBoldText(true);
            label(c,value(power),16,44,ink);p.setFakeBoldText(false);label(c,"dBm",40,15,grey);
            c.save();c.rotate(diff(prefs.getInt(key()+"h",heading),heading));
            Path arrow=new Path();arrow.moveTo(0,-116);arrow.lineTo(12,-92);arrow.lineTo(0,-97);arrow.lineTo(-12,-92);arrow.close();
            p.setColor(prefs.contains(key())?green:0xff167df5);c.drawPath(arrow,p);c.restore();
        }
    }
}
