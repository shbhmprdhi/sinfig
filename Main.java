package in.sinfig;

import android.app.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.content.*;
import android.hardware.*;
import android.telephony.*;


public class Main extends Activity implements SensorEventListener {
    final int ink=0xff142d28, green=0xff008954, mint=0xffe4f7ef, grey=0xff536c65;
    final int NA=Integer.MAX_VALUE;
    SensorManager sensors;
    TelephonyManager phone;
    SharedPreferences prefs;
    Dial dial;
    TextView network,pose,metrics,hint,best,guide;
    Button zero,lock;
    TextView learning;
    int lean,leanAnchor,count;
    boolean reliable;
    String sampling="";
    long previous;
    int[] levels=new int[3],sinrs=new int[3],rsrqs=new int[3];
    int median(int[] a){
        int[] copy=a.clone();
        java.util.Arrays.sort(copy);
        return copy[1];
    }
    int qualityScore(int[] a){
        for(int n:a)if(n==NA)return -200;
        return median(a);
    }
    void restart(){
        still=now();anchor=heading;elevation=tilt;leanAnchor=lean;count=0;
    }
    int heading,tilt,power=NA,quality=NA,noise=NA,anchor,elevation;
    long still,last;
    boolean ready,active,registered;
    String band="",reference="";
    int base=NA;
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
        learning=line(card,"",14,grey);
        lock=button(card,"Lock best direction",green,Color.WHITE);
        lock.setOnClickListener(v->{
            String k=key();
            if(k.equals("lock"))prefs.edit().remove("lock").apply();
            else if(prefs.contains(k)){
                SharedPreferences.Editor edit=prefs.edit().putString("lockedRadio",k);
                for(String suffix:new String[]{"","h","t","l","s","q"})
                    edit.putInt("lock"+suffix,prefs.getInt(k+suffix,0));
                edit.apply();
            }
            refresh();
        });
        zero=button(card,"Set zero here",mint,green);
        zero.setOnClickListener(v->{if(fresh()){base=power;reference=band;refresh();}});
        button(card,"Clear saved angles",mint,green).setOnClickListener(v->{
            new AlertDialog.Builder(this).setTitle("Forget all saved directions?")
                .setMessage("This clears the lock and both 5G and LTE records.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{
                    prefs.edit().clear().apply();restart();refresh();
                }).show();
        });
        line(body,"Stay in the same spot. Match all three angles.\nPositive lean raises the right edge. Clear records when moving to a new spot.",13,grey);
        setContentView(scroll);
    }
    protected void onResume(){
        super.onResume();active=true;last=-1;previous=-1000;count=0;ready=false;power=quality=noise=NA;band="";
        sensors.registerListener(this,sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR),SensorManager.SENSOR_DELAY_UI);
        try{phone.registerTelephonyCallback(getMainExecutor(),radio);registered=true;}
        catch(RuntimeException ex){band="Signal access unavailable";}
        tick.run();
    }
    protected void onPause(){
        active=false;
        if(registered)phone.unregisterTelephonyCallback(radio);
        registered=false;sensors.unregisterListener(this);dial.removeCallbacks(tick);super.onPause();
    }
    Runnable tick=new Runnable(){public void run(){
        if(active){
            try{
                SignalStrength sample=phone.getSignalStrength();
                if(sample!=null)radio.onSignalStrengthsChanged(sample);
            }catch(RuntimeException ignored){}
            refresh();dial.postDelayed(this,500);}
    }};
    public void onAccuracyChanged(Sensor s,int a){}
    public void onSensorChanged(SensorEvent e){
        SensorManager.getRotationMatrixFromVector(matrix,e.values);
        heading=(360+(int)Math.round(Math.toDegrees(Math.atan2(-matrix[3],matrix[0]))))%360;
        tilt=(int)Math.round(Math.toDegrees(Math.atan2(matrix[7],matrix[8])));
        lean=(int)Math.round(Math.toDegrees(Math.asin(Math.max(-1f,Math.min(1f,matrix[6])))));
        boolean ok=e.accuracy!=SensorManager.SENSOR_STATUS_UNRELIABLE &&
            (e.values.length<5||e.values[4]<0||e.values[4]<=Math.toRadians(20)) && Math.abs(lean)<80;
        if(!ready||!ok||!reliable||Math.abs(diff(heading,anchor))>4||
            Math.abs(diff(tilt,elevation))>4||Math.abs(lean-leanAnchor)>4)restart();
        reliable=ok;ready=true;refresh();
    }
    class Radio extends TelephonyCallback implements TelephonyCallback.SignalStrengthsListener {
        public void onSignalStrengthsChanged(SignalStrength s){
            if(!active||s==null||s.getTimestampMillis()<=last)return;
            power=quality=noise=NA;band="";
            for(CellSignalStrengthNr n:s.getCellSignalStrengths(CellSignalStrengthNr.class)){
                if(n.getSsRsrp()!=NA){
                    power=n.getSsRsrp();quality=n.getSsRsrq();noise=n.getSsSinr();band="5G NR";break;
                }
            }
            if(power==NA)for(CellSignalStrengthLte n:s.getCellSignalStrengths(CellSignalStrengthLte.class)){
                if(n.getRsrp()!=NA){power=n.getRsrp();quality=n.getRsrq();band="LTE";break;}
            }
            last=s.getTimestampMillis();
            if(power!=NA&&!band.equals(reference)){reference=band;base=power;}
            if(!sampling.equals(band)||last-previous>30000||power==NA)count=0;
            sampling=band;
            if(ready&&reliable&&fresh()&&last-still>=1500&&last-previous>=400){
                previous=last;
                levels[count]=power;sinrs[count]=noise;rsrqs[count]=quality;
                if(++count==3){
                    record(median(levels),qualityScore(sinrs),qualityScore(rsrqs));
                    count=0;
                }
            }
            refresh();
        }
    }
    void record(int p,int sn,int q){
        int old=prefs.getInt(band,-200),os=prefs.getInt(band+"s",-200),oq=prefs.getInt(band+"q",-200);
        boolean better=p>old || (p==old && (sn>os || (sn==os && q>oq)));
        SharedPreferences.Editor edit=prefs.edit().putString("recent",band);
        if(better)edit.putInt(band,p).putInt(band+"h",heading).putInt(band+"t",tilt)
            .putInt(band+"l",lean).putInt(band+"s",sn).putInt(band+"q",q);
        edit.apply();
    }
    boolean fresh(){return power!=NA&&now()-last<5000;}
    String liveKey(){return power==NA?prefs.getString("recent",""):band;}
    String key(){return prefs.contains("lock")?"lock":liveKey();}
    int gain(){return power==NA||base==NA?0:power-base;}
    void refresh(){
        String k=key();
        int h=prefs.getInt(k+"h",0),t=prefs.getInt(k+"t",0);
        network.setText(power==NA?(band.isEmpty()?"Waiting for 5G or LTE":band):band+(fresh()?"   •   Updated ":"   •   Last report ")+Math.max(0,now()-last)/1000+"s ago");
        pose.setText(ready?heading+"°   ·   Tilt "+tilt+"°   ·   Lean "+lean+"°":"Waiting for orientation");
        hint.setText(power==NA?"Waiting for signal":!fresh()?"Reading paused · waiting for modem":"RSRP  "+power+" dBm    ·    Zero  "+base+" dBm");
        metrics.setText("RSRP  "+value(power)+" dBm\nRSRQ  "+value(quality)+" dB       SINR  "+value(noise)+" dB");
        boolean locked=k.equals("lock");
        String live=liveKey();
        String target=locked?prefs.getString("lockedRadio",""):k;
        String progress=!ready?"Waiting for motion sensor":!reliable?
            (Math.abs(lean)>=80?"Hold in portrait for compass guidance":"Compass uncertain · move in a figure eight"):
            now()-still<1500?"Hold still…":!fresh()?"Waiting for a fresh radio report":"Sampling";
        if(prefs.contains(k)){
            int n=prefs.getInt(k,0),l=prefs.getInt(k+"l",0);
            int dh=diff(h,heading),dt=diff(t,tilt),dl=l-lean;
            best.setText((locked?"Locked  ":"Best  ")+target+"   "+n+" dBm\n"+h+"°   ·   Tilt "+t+"°   ·   Lean "+l+"°");
            guide.setText(!ready||!reliable?"Guidance paused":Math.abs(dh)>4?(dh>0?"Turn right ":"Turn left ")+Math.abs(dh)+"°":
                Math.abs(dt)>4?"Adjust tilt by "+(dt>0?"+":"")+dt+"°":
                Math.abs(dl)>4?(dl>0?"Raise right edge ":"Lower right edge ")+Math.abs(dl)+"°":
                "Angles matched"+(fresh()&&band.equals(target)?"   ·   "+(power-n>=0?"+":"")+(power-n)+" dB vs saved":""));
        }else{best.setText("Find your best angle");guide.setText("Pause for three fresh reports at each angle");}
        learning.setText(progress+"   ·   "+count+"/3"+(locked&&prefs.contains(live)?
            "\nBest "+live+"  "+prefs.getInt(live,0)+" dBm at "+prefs.getInt(live+"h",0)+"°":""));
        lock.setEnabled(prefs.contains(k));lock.setAlpha(lock.isEnabled()?1f:.5f);
        lock.setText(locked?"Unlock and follow best":"Lock best direction");
        zero.setEnabled(fresh());zero.setAlpha(fresh()?1f:.5f);
        dial.invalidate();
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
                p.setColor(!fresh()?grey:gain()>0?green:gain()<0?0xffda5439:0xff167df5);
                c.drawArc(-82,-82,82,82,-90,Math.max(-175,Math.min(175,gain()*10)),false,p);
            }
            p.setStyle(Paint.Style.FILL);
            label(c,fresh()?"CHANGE":"LAST",-29,12,grey);p.setFakeBoldText(true);
            label(c,power==NA?"—":(gain()>0?"+":"")+gain(),16,44,!fresh()?grey:gain()>0?green:gain()<0?0xffda5439:ink);p.setFakeBoldText(false);label(c,"dB",40,15,grey);
            if(!ready||!reliable)return;
            c.save();c.rotate(diff(prefs.getInt(key()+"h",heading),heading));
            Path arrow=new Path();arrow.moveTo(0,-116);arrow.lineTo(12,-92);arrow.lineTo(0,-97);arrow.lineTo(-12,-92);arrow.close();
            p.setColor(prefs.contains(key())?green:0xff167df5);c.drawPath(arrow,p);c.restore();
        }
    }
}
