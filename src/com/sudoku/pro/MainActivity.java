package com.sudoku.pro;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;
import android.os.*;import android.view.*;import android.widget.*;
import java.text.SimpleDateFormat;import java.util.*;import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int TYPE_CLASSIC=0,TYPE_DAILY=1,TYPE_LEVEL=2;
    SharedPreferences pref; SoundFx sound=new SoundFx();
    ExecutorService exec=Executors.newSingleThreadExecutor();
    Handler handler=new Handler(Looper.getMainLooper());
    boolean bn=false,relaxed=true,paused=false,gameOver=false,won=false;
    int difficulty=0,type=0,level=1,selected=-1,mistakes=0,hintsUsed=0,elapsed=0,coins=100,score=0;
    String screen="home"; boolean splashDone=false;
    int[] puzzle=new int[81],solution=new int[81],values=new int[81],notes=new int[81];
    boolean[] given=new boolean[81];
    String dailyDate=""; boolean counted=false,rewarded=false;
    Deque<String> undoStack=new ArrayDeque<>();
    BoardView board; TextView timerText,mistakeText,msgText,coinText,scoreText,heartsText; Button[] numBtns=new Button[10]; Button hintBtn;
    View pauseOverlay,gameContent; TextView pauseTimeText;
    ConfettiView confetti; long lastTick=0; boolean inGame=false;
    Runnable ticker=new Runnable(){public void run(){
        int next=SudokuEngine.timerAfterTick(elapsed,inGame,paused,gameOver,won);
        if(next!=elapsed){elapsed=next;if(timerText!=null)timerText.setText("\u25F7  "+fmtTime(elapsed));if(elapsed%5==0)saveGame();}
        handler.postDelayed(this,1000);
    }};

    String t(String en,String bnText){return bn?bnText:en;}
    String diffName(int d){return new String[]{t("Easy","সহজ"),t("Medium","মাঝারি"),t("Hard","কঠিন"),t("Expert","বিশেষজ্ঞ")}[d];}
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        pref=getSharedPreferences("sudokupro",MODE_PRIVATE);
        bn=pref.getBoolean("bn",false);relaxed=pref.getBoolean("relaxed",true);
        coins=pref.getInt("coins",100);
        // v1.4: play interface opens by default in the dark navy blurred style
        // (the reference screenshot); the moon toggle can still switch to light.
        if(!pref.getBoolean("v14DarkDefault",false))pref.edit().putBoolean("night",true).putBoolean("v14DarkDefault",true).apply();
        if(!pref.contains("tune"))pref.edit().putString("tune",
            SudokuEngine.defaultTune(pref.contains("music"),pref.getBoolean("music",false))).apply();
        // v1.5: The tune should always play, but v1.4 inherited a
        // muted speaker / old music-off state, so nothing was heard. Turn sound
        // and tune ON once on upgrade (Auto unless a specific tune was chosen);
        // after that his own mute/Off choices are respected.
        if(!pref.getBoolean("v15SoundOn",false)){
            String cur=SudokuEngine.normalizeTune(pref.getString("tune","auto"));
            pref.edit().putBoolean("sound",true)
                .putString("tune","off".equals(cur)?"auto":cur)
                .putBoolean("v15SoundOn",true).apply();
        }
        // v1.6: tune was still silent on device after v1.5, so audio was
        // rebuilt on MediaPlayer + bundled WAV loops. Force sound/tune ON once
        // more on upgrade; after that his mute/Off choices are respected.
        if(!pref.getBoolean("v16SoundOn",false)){
            String cur=SudokuEngine.normalizeTune(pref.getString("tune","auto"));
            pref.edit().putBoolean("sound",true)
                .putString("tune","off".equals(cur)?"auto":cur)
                .putBoolean("v16SoundOn",true).apply();
        }
        // v1.7: split the old master "sound" switch into independent game
        // sounds + tune (game sounds off, tune keeps playing). A
        // previously muted phone meant game sounds off, tune on; his chosen
        // tune keeps playing either way. Runs once, then both are his.
        if(!pref.getBoolean("v17SplitSound",false)){
            boolean legacySound=pref.getBoolean("sound",true);
            pref.edit()
                .putBoolean("gameSounds",SudokuEngine.migrateGameSounds(
                    pref.contains("gameSounds"),pref.getBoolean("gameSounds",true),legacySound))
                .putString("tune",SudokuEngine.tuneAfterSplit(pref.getString("tune","auto"),legacySound))
                .putBoolean("v17SplitSound",true).apply();
        }
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        sound.init(this,pref.getBoolean("gameSounds",true),pref.getString("tune","auto"));
        if(Build.VERSION.SDK_INT>=33){
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::handleBack);
        }
        handler.postDelayed(ticker,1000);
        showOpening();
    }
    @Override protected void onPause(){
        super.onPause();sound.setForeground(false);
        // Leaving the app pauses the clock at the exact elapsed time; it never resets.
        if(inGame&&!won&&!gameOver){paused=true;saveGame();}
        else if(inGame)saveGame();
    }
    @Override protected void onResume(){
        super.onResume();sound.setForeground(true);sound.ensurePlaying();
        if(inGame&&paused&&"game".equals(screen))showPauseOverlay();
    }
    // First tap after launch also (re)starts the tune if the audio thread died.
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getAction()==MotionEvent.ACTION_DOWN)sound.ensurePlaying();
        return super.dispatchTouchEvent(e);
    }
    @Override protected void onDestroy(){handler.removeCallbacks(ticker);exec.shutdownNow();sound.release();super.onDestroy();}
    // View haptic feedback needs no VIBRATE permission (the app stays zero-permission).
    void vibrate(long ms){
        if(!pref.getBoolean("vib",true))return;
        try{
            View root=getWindow().getDecorView();root.setHapticFeedbackEnabled(true);
            int kind=ms>=80?(Build.VERSION.SDK_INT>=30?HapticFeedbackConstants.REJECT:HapticFeedbackConstants.LONG_PRESS)
                    :ms>=30?HapticFeedbackConstants.CONTEXT_CLICK:HapticFeedbackConstants.CLOCK_TICK;
            root.performHapticFeedback(kind,HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
            if(ms>=80)handler.postDelayed(()->{try{root.performHapticFeedback(kind,HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);}catch(Exception ignored){}},130);
        }catch(Exception ignored){}
    }
    void wrongVibrate(){vibrate(140);}
    void sfx(String n){sound.play(n);}

    static class Bg extends FrameLayout{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final float[][] stars=new float[70][3];
        Bg(Context c){super(c);setWillNotDraw(false);Random r=new Random(42);for(int i=0;i<stars.length;i++){stars[i][0]=r.nextFloat();stars[i][1]=r.nextFloat();stars[i][2]=1+r.nextFloat()*3;}}
        @Override protected void onDraw(Canvas cv){
            p.setAlpha(255);p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(0,0,getWidth(),getHeight(),new int[]{0xFF2B386B,0xFF223266,0xFF1B2857,0xFF16224C},null,Shader.TileMode.CLAMP));
            cv.drawRect(0,0,getWidth(),getHeight(),p);p.setShader(null);
            p.setColor(0x223D5AFE);cv.drawCircle(getWidth()*.85f,getHeight()*.08f,getWidth()*.45f,p);
            p.setColor(0x1A1393F6);cv.drawCircle(getWidth()*.05f,getHeight()*.9f,getWidth()*.5f,p);
            for(float[] s:stars){p.setColor(0x88FFFFFF);cv.drawCircle(s[0]*getWidth(),s[1]*getHeight(),s[2],p);}
            p.setColor(0x18FFFFFF);p.setTextSize(getWidth()*.22f);p.setTypeface(Typeface.DEFAULT_BOLD);
            cv.drawText("9",getWidth()*.78f,getHeight()*.32f,p);cv.drawText("5",getWidth()*.02f,getHeight()*.62f,p);
            super.onDraw(cv);
        }
    }
    static class BlueBg extends FrameLayout{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); final boolean night;
        BlueBg(Context c,boolean night){super(c);setWillNotDraw(false);this.night=night;}
        @Override protected void onDraw(Canvas cv){
            // Root cause of the light->dark jump after a tap: this Paint kept the
            // checker squares' low alpha, so on redraw the gradient painted at
            // ~8% over the dark window. Reset alpha/colour before the gradient.
            p.setAlpha(255);p.setColor(Color.WHITE);
            int[] cols=night?new int[]{0xFF2B386B,0xFF223266,0xFF1B2857}:new int[]{0xFF19B5FE,0xFF0E9BF2,0xFF0787E8};
            p.setShader(new LinearGradient(0,0,0,getHeight(),cols,null,Shader.TileMode.CLAMP));
            cv.drawRect(0,0,getWidth(),getHeight(),p);p.setShader(null);
            float sq=getWidth()/4f; p.setColor(0x14FFFFFF);
            for(int r=0;r<10;r++)for(int c=0;c<4;c++)if((r+c)%2==0)cv.drawRect(c*sq,r*sq,(c+1)*sq,(r+1)*sq,p);
            // soft blurred glows (layered translucent circles)
            for(int i=4;i>=1;i--){p.setColor(night?0x143D5AFE:0x14FFFFFF);
                cv.drawCircle(getWidth()*.9f,getHeight()*.05f,getWidth()*.11f*i,p);
                cv.drawCircle(getWidth()*.05f,getHeight()*.92f,getWidth()*.12f*i,p);}
            p.setAlpha(255);
            super.onDraw(cv);
        }
    }
    static class LogoView extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private final long start=System.currentTimeMillis();
        LogoView(Context c){super(c);}
        @Override protected void onDraw(Canvas cv){
            float w=getWidth(),h=getHeight(); long now=System.currentTimeMillis();
            float t=Math.min(1,(now-start)/1500f);p.setAlpha(255);p.setColor(Color.WHITE);
            // light bright-blue game background (matches play interface)
            p.setShader(new LinearGradient(0,0,0,h,new int[]{0xFF2B386B,0xFF223266,0xFF1B2857},null,Shader.TileMode.CLAMP));
            cv.drawRect(0,0,w,h,p);p.setShader(null);
            float sq=w/4f;p.setColor(0x14FFFFFF);
            for(int r=0;r<10;r++)for(int c=0;c<4;c++)if((r+c)%2==0)cv.drawRect(c*sq,r*sq,(c+1)*sq,(r+1)*sq,p);
            p.setColor(0x22FFFFFF);cv.drawCircle(w*.9f,h*.05f,w*.42f,p);
            // animated 3x3 tile cluster: tiles pop in one by one, numbers settle, sparkles twinkle
            float gw=w*.62f,cell=gw/3f,gx=(w-gw)/2,gy=h*.30f;
            int[] nums={5,3,0,6,0,8,0,9,1};
            for(int i=0;i<9;i++){
                int r=i/3,c=i%3;
                float lt=Math.max(0,Math.min(1,(t*1.25f-i*.07f)));
                float ease=1-(1-lt)*(1-lt); float scale=.55f+.45f*ease;
                float cx=gx+(c+.5f)*cell,cy=gy+(r+.5f)*cell+(1-ease)*cell*.55f;
                float half=cell*.44f*scale;
                p.setColor(0x33003A66);
                cv.drawRoundRect(new RectF(cx-half,cy-half+cell*.045f,cx+half,cy+half+cell*.045f),cell*.16f,cell*.16f,p);
                boolean given=nums[i]!=0;
                p.setColor(given?0xFFFFFFFF:(i==4?0xFFFFE93B:0xFF1393F6));
                cv.drawRoundRect(new RectF(cx-half,cy-half,cx+half,cy+half),cell*.16f,cell*.16f,p);
                if(given&&lt>.35f){
                    p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
                    p.setTextSize(cell*.52f*scale);p.setColor(0xFF1287E8);
                    Paint.FontMetrics fm=p.getFontMetrics();
                    cv.drawText(String.valueOf(nums[i]),cx,cy-(fm.ascent+fm.descent)/2,p);
                }
                if(i==4&&lt>.6f){ // centre sparkle
                    float tw=.6f+.4f*(float)Math.sin(now/180.0);
                    p.setColor(Color.argb((int)(220*tw),255,255,255));p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(cell*.5f);cv.drawText("\u2726",cx,cy+cell*.18f,p);
                }
            }
            // sparkles around
            p.setTextAlign(Paint.Align.CENTER);p.setColor(0xCCFFFFFF);
            float[][] sp={{.16f,.27f},{.84f,.30f},{.20f,.58f},{.82f,.56f}};
            for(int i=0;i<sp.length;i++){
                float tw=.45f+.55f*(float)Math.abs(Math.sin(now/260.0+i*1.7));
                p.setTextSize(w*.045f*tw+.001f);cv.drawText("\u2726",w*sp[i][0],h*sp[i][1],p);
            }
            // title rises in
            float tt=Math.max(0,Math.min(1,t*1.6f));float te=1-(1-tt)*(1-tt);
            float ty=h*.185f+(1-te)*h*.03f;
            p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setShadowLayer(w*.012f,0,w*.008f,0xFF0B63CE);
            p.setColor(Color.WHITE);p.setTextSize(w*.118f);
            cv.drawText("SUDOKU PRO",w/2,ty,p);
            p.setShadowLayer(0,0,0,0);
            p.setColor(0xFFFFE93B);p.setTextSize(w*.036f);
            cv.drawText("\u2726  CLASSIC \u2022 DAILY \u2022 LEVELS  \u2726",w/2,h*.235f,p);
            p.setColor(Color.WHITE);p.setTypeface(Typeface.create(Typeface.SERIF,Typeface.ITALIC));
            p.setTextSize(w*.043f);
            cv.drawText("\u201CEvery number has its place.\u201D",w/2,h*.72f,p);
            // loading dots
            for(int i=0;i<3;i++){
                float ph=.5f+.5f*(float)Math.sin(now/220.0-i*1.1);
                p.setColor(Color.argb((int)(90+165*ph),255,233,59));
                cv.drawCircle(w/2+(i-1)*w*.055f,h*.775f,w*.013f*(0.7f+.5f*ph),p);
            }
            postInvalidateOnAnimation();
        }
    }
    /** Proper rubber/eraser button drawn like the reference (tilted eraser). */
    static class EraserView extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        EraserView(Context c){super(c);setClickable(true);setContentDescription("Eraser");}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()==MotionEvent.ACTION_DOWN)animate().scaleX(.93f).scaleY(.93f).setDuration(70).start();
            if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL)animate().scaleX(1).scaleY(1).setDuration(120).start();
            return super.onTouchEvent(e);
        }
        @Override protected void onDraw(Canvas cv){
            float w=getWidth(),h=getHeight();
            p.setColor(0x33003A66);cv.drawRoundRect(new RectF(0,h*.06f,w,h),h*.18f,h*.18f,p);
            p.setShader(new LinearGradient(0,0,0,h,new int[]{0xFFBFE9FF,0xFF8FD8FF},null,Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(0,0,w,h*.96f),h*.18f,h*.18f,p);p.setShader(null);
            cv.save();cv.translate(w/2,h*.48f);cv.rotate(-32);
            float ew=w*.58f,eh=h*.34f;
            p.setStyle(Paint.Style.FILL);p.setColor(0xFFFFFFFF);
            cv.drawRoundRect(new RectF(-ew/2,-eh/2,ew/2,eh/2),eh*.28f,eh*.28f,p);
            p.setColor(0xFF7ED3F7);
            cv.drawRoundRect(new RectF(-ew/2,-eh/2,-ew*.08f,eh/2),eh*.28f,eh*.28f,p);
            cv.drawRect(-ew*.16f,-eh/2,-ew*.08f,eh/2,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(2f,h*.045f));p.setColor(0xFF0B63CE);
            cv.drawRoundRect(new RectF(-ew/2,-eh/2,ew/2,eh/2),eh*.28f,eh*.28f,p);
            cv.drawLine(-ew*.08f,-eh/2,-ew*.08f,eh/2,p);
            p.setStyle(Paint.Style.FILL);cv.restore();
        }
    }
    void showOpening(){
        screen="opening";LogoView logo=new LogoView(this);logo.setFitsSystemWindows(true);
        logo.setOnClickListener(v->{if(!splashDone){splashDone=true;showHome();}});
        setContentView(logo);
        handler.postDelayed(()->{if(!splashDone&&"opening".equals(screen)){splashDone=true;showHome();}},2000);
    }
    Bg root(){Bg b=new Bg(this);b.setFitsSystemWindows(true);return b;}
    GradientDrawable grad(int c1,int c2,float radius,int stroke){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{c1,c2});
        g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1.5f),stroke);return g;
    }
    TextView text(String s,float sp,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);v.setGravity(Gravity.CENTER);return v;
    }
    Button btn(String s,int c1,int c2,float sp){
        Button b=new Button(this);b.setText(s);b.setTextSize(sp);b.setTextColor(Color.WHITE);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(grad(c1,c2,16,0xFFFDE68A));b.setAllCaps(false);b.setMinHeight(0);b.setMinWidth(0);b.setPadding(dp(6),0,dp(6),0);b.setGravity(Gravity.CENTER);
        b.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_DOWN)v.animate().scaleX(.96f).scaleY(.96f).setDuration(70).start();
            if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL)v.animate().scaleX(1).scaleY(1).setDuration(120).start();
            return false;
        });
        return b;
    }
    LinearLayout col(int pad){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(pad),dp(pad),dp(pad),dp(pad));return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void add(LinearLayout parent,View v,int h,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h>0?dp(h):-2);lp.topMargin=dp(top);parent.addView(v,lp);
    }
    void addW(LinearLayout parent,View v,float weight,int h,int left){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,h>0?dp(h):-2,weight);lp.leftMargin=dp(left);parent.addView(v,lp);
    }
    void spacer(LinearLayout parent,float weight){
        View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(-1,0,weight));
    }
    int screenHdp(){return Math.round(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density);}
    ScrollView scroll(View v){ScrollView s=new ScrollView(this);s.setFillViewport(true);s.addView(v);return s;}
    String fmtTime(int sec){return String.format(Locale.US,"%02d:%02d",sec/60,sec%60);}
    int streak(){return pref.getInt("streak",0);}


    // ---- bottom navigation: Statistics | Home | More (Sudoku blue/yellow) ----
    View navItem(String icon,String label,boolean selected,Runnable action){
        LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);item.setClickable(true);item.setContentDescription(label);
        LinearLayout pill=new LinearLayout(this);pill.setOrientation(LinearLayout.VERTICAL);pill.setGravity(Gravity.CENTER);
        if(selected)pill.setBackground(grad(0xFFFFE93B,0xFFFFC400,16,0));
        TextView ic=text(icon,19,selected?0xFF0B3D91:0xFFB9C8FF,true);
        TextView lb=text(label,12,selected?0xFF0B3D91:0xFFB9C8FF,true);lb.setSingleLine(true);
        pill.addView(ic,new LinearLayout.LayoutParams(-1,dp(26)));
        pill.addView(lb,new LinearLayout.LayoutParams(-1,dp(18)));
        LinearLayout.LayoutParams plp=new LinearLayout.LayoutParams(dp(96),dp(50));plp.gravity=Gravity.CENTER;
        item.addView(pill,plp);
        item.setOnClickListener(v->{sfx("tap");action.run();});
        return item;
    }
    LinearLayout bottomNav(String selected){
        LinearLayout nav=row();nav.setBackground(grad(0xFF223266,0xFF1B2857,0,0));
        nav.setPadding(dp(8),dp(6),dp(8),dp(6));nav.setElevation(dp(8));
        addW(nav,navItem("\uD83D\uDCCA",t("Statistics","\u09AA\u09B0\u09BF\u09B8\u0982\u0996\u09CD\u09AF\u09BE\u09A8"),"stats".equals(selected),()->showStats()),1,62,0);
        addW(nav,navItem("\uD83C\uDFE0",t("Home","\u09B9\u09CB\u09AE"),"home".equals(selected),()->showHome()),1,62,0);
        addW(nav,navItem("\u2022\u2022\u2022",t("More","\u0986\u09B0\u0993"),"more".equals(selected),()->showMore()),1,62,0);
        return nav;
    }
    /** Wrap a main (non-game) screen content with the fixed bottom nav. */
    void setMainContent(FrameLayout bg,View content,String selected){
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        wrap.addView(bottomNav(selected),new LinearLayout.LayoutParams(-1,dp(74)));
        bg.addView(wrap,new FrameLayout.LayoutParams(-1,-1));setContentView(bg);
    }
    String tuneLabel(String id){
        switch(id){
            case "auto":return t("Auto","\u0985\u099F\u09CB");
            case "garden":return t("Garden","\u09AC\u09BE\u0997\u09BE\u09A8");
            case "calm":return t("Calm","\u09B6\u09BE\u09A8\u09CD\u09A4");
            case "bounce":return t("Bounce","\u09AC\u09BE\u0989\u09A8\u09CD\u09B8");
            case "dusk":return t("Dusk","\u0997\u09CB\u09A7\u09C2\u09B2\u09BF");
            case "quest":return t("Quest","\u0995\u09CB\u09AF\u09BC\u09C7\u09B8\u09CD\u099F");
            case "santur":return t("Santur","\u09B8\u09A8\u09CD\u09A4\u09C1\u09B0");
            case "off":return t("Off","\u09AC\u09A8\u09CD\u09A7");
            case "musicbox":return t("Music box","\u09AE\u09BF\u0989\u099C\u09BF\u0995 \u09AC\u0995\u09CD\u09B8");
            case "rain":return t("Rain","\u09AC\u09C3\u09B7\u09CD\u099F\u09BF");
            case "arcade":return t("Arcade","\u0986\u09B0\u09CD\u0995\u09C7\u09A1");
            case "cafe":return t("Caf\u00E9","\u0995\u09CD\u09AF\u09BE\u09AB\u09C7");
            default:return id;
        }
    }
    void showMore(){
        inGame=false;screen="more";Bg bg=root();LinearLayout l=col(20);
        boolean compact=screenHdp()<720;
        add(l,text(t("More","\u0986\u09B0\u0993"),compact?26:30,Color.WHITE,true),compact?38:44,compact?4:10);
        // Tune selector (in Sudoku blue/yellow)
        LinearLayout tuneBox=new LinearLayout(this);tuneBox.setOrientation(LinearLayout.VERTICAL);
        tuneBox.setBackground(grad(0xFF223266,0xFF1B2857,20,0xFF3D5AFE));tuneBox.setPadding(dp(12),dp(10),dp(12),dp(12));
        TextView tuneTitle=text("\u266B  "+t("Tune","\u09B8\u09C1\u09B0"),19,Color.WHITE,true);
        tuneTitle.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        tuneBox.addView(tuneTitle,new LinearLayout.LayoutParams(-1,dp(32)));
        String[][] tuneRows={{"auto","garden","calm","bounce"},{"dusk","quest","santur","off"},{"musicbox","rain","arcade","cafe"}};
        String current=SudokuEngine.normalizeTune(pref.getString("tune","auto"));
        int tuneH=compact?40:46;
        for(String[] rowIds:tuneRows){
            LinearLayout rr=row();
            for(int i=0;i<rowIds.length;i++){
                final String id=rowIds[i];boolean sel=id.equals(current);
                Button b=btn(tuneLabel(id),sel?0xFFFFE93B:0xFF2A357A,sel?0xFFFFC400:0xFF1E2A66,
                    "musicbox".equals(id)?11.5f:(compact?13:14));
                b.setTextColor(sel?0xFF0B3D91:0xFFDCE6FF);b.setSingleLine(true);b.setPadding(dp(2),0,dp(2),0);
                b.setContentDescription(t("Tune","সুর")+": "+tuneLabel(id));
                b.setOnClickListener(v->{
                    // Selecting a tune previews immediately (chime + loop),
                    // independent of the game-sounds switch.
                    pref.edit().putString("tune",id).apply();
                    sound.setTune(id);sound.ensurePlaying();
                    showMore();
                });
                addW(rr,b,1,tuneH,i==0?0:7);
            }
            LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,dp(tuneH));rlp.topMargin=dp(7);
            tuneBox.addView(rr,rlp);
        }
        // Game sounds toggle beside the tune selector: SFX off, tune keeps playing.
        LinearLayout gsRow=row();
        LinearLayout gsText=new LinearLayout(this);gsText.setOrientation(LinearLayout.VERTICAL);
        TextView gsLabel=text("\uD83D\uDD0A  "+t("Game sounds","\u0996\u09C7\u09B2\u09BE\u09B0 \u09B6\u09AC\u09CD\u09A6"),16,Color.WHITE,true);
        gsLabel.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        gsText.addView(gsLabel,new LinearLayout.LayoutParams(-1,dp(24)));
        TextView gsHint=text(t("Tune keeps playing \u266B",
            "\u09B8\u09C1\u09B0 \u099A\u09B2\u09A4\u09C7\u0987 \u09A5\u09BE\u0995\u09AC\u09C7 \u266B"),11.5f,0xFFB9C8FF,false);
        gsHint.setSingleLine(true);
        gsHint.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        gsText.addView(gsHint,new LinearLayout.LayoutParams(-1,dp(18)));
        addW(gsRow,gsText,1,42,0);
        boolean gsOn=pref.getBoolean("gameSounds",true);
        Button gsBtn=btn(gsOn?t("ON","\u099A\u09BE\u09B2\u09C1"):t("OFF","\u09AC\u09A8\u09CD\u09A7"),
            gsOn?0xFF22C55E:0xFF475569,gsOn?0xFF059669:0xFF334155,15);
        gsBtn.setContentDescription(t("Game sounds","\u0996\u09C7\u09B2\u09BE\u09B0 \u09B6\u09AC\u09CD\u09A6")+": "+(gsOn?t("ON","\u099A\u09BE\u09B2\u09C1"):t("OFF","\u09AC\u09A8\u09CD\u09A7")));
        gsBtn.setOnClickListener(v->{
            boolean on=!pref.getBoolean("gameSounds",true);
            pref.edit().putBoolean("gameSounds",on).apply();sound.setGameSounds(on);
            if(on)sfx("tap"); // audible confirmation only when switching on
            showMore();
        });
        addW(gsRow,gsBtn,0,42,8);gsBtn.getLayoutParams().width=dp(84);
        LinearLayout.LayoutParams gslp=new LinearLayout.LayoutParams(-1,dp(42));gslp.topMargin=dp(10);
        tuneBox.addView(gsRow,gslp);
        add(l,tuneBox,0,compact?8:14);
        spacer(l,0.5f);
        Button set=btn("\u2699  "+t("Settings","\u09B8\u09C7\u099F\u09BF\u0982\u09B8"),0xFF4338CA,0xFF7C3AED,20);
        set.setOnClickListener(v->{sfx("tap");showSettings();});add(l,set,compact?54:64,10);
        Button how=btn("\u2753  "+t("How to Play","\u0995\u09C0\u09AD\u09BE\u09AC\u09C7 \u0996\u09C7\u09B2\u09BE\u09AC\u09C7\u09A8"),0xFF0EA5E9,0xFF6366F1,20);
        how.setOnClickListener(v->{sfx("tap");showHow();});add(l,how,compact?54:64,12);
        spacer(l,1f);
        add(l,text("Sudoku Pro v1.0.0\n"+t("Offline \u2022 No ads \u2022 No permissions","\u0985\u09AB\u09B2\u09BE\u0987\u09A8 \u2022 \u09AC\u09BF\u099C\u09CD\u099E\u09BE\u09AA\u09A8 \u09A8\u09C7\u0987 \u2022 \u0985\u09A8\u09C1\u09AE\u09A4\u09BF \u09B2\u09BE\u0997\u09C7 \u09A8\u09BE"),14,0xFFC7D2FE,false),48,0);
        setMainContent(bg,l,"more");
    }
    void showHome(){
        inGame=false;screen="home";Bg bg=root();LinearLayout l=col(18);
        boolean compact=screenHdp()<720;
        LinearLayout top=row();
        TextView coin=text("\uD83E\uDE99 "+coins+"    \uD83D\uDD25 "+streak(),16,0xFFFDE68A,true);
        coin.setBackground(grad(0xFF312E81,0xFF581C87,24,0xFFF59E0B));addW(top,coin,1,48,0);
        add(l,top,48,4);
        spacer(l,0.7f);
        TextView logo=text("SUDOKU PRO",compact?36:42,Color.WHITE,true);logo.setShadowLayer(dp(4),0,dp(3),0xFFEC4899);
        add(l,logo,54,0);
        spacer(l,0.7f);
        if(pref.contains("save")){
            Button cont=btn("\u25B6  "+t("Continue game","\u0996\u09C7\u09B2\u09BE \u099A\u09BE\u09B2\u09BF\u09AF\u09BC\u09C7 \u09AF\u09BE\u09A8"),0xFF16A34A,0xFF059669,19);
            cont.setOnClickListener(v->{sfx("tap");if(loadGame())showGame();});
            add(l,cont,compact?52:58,0);
        }
        Button rel=btn("\uD83D\uDE0C  "+t("Relaxed","\u0986\u09B0\u09BE\u09AE"),0xFFF59E0B,0xFFEC4899,22);
        rel.setOnClickListener(v->{relaxed=true;pref.edit().putBoolean("relaxed",true).apply();sfx("tap");showMode();});
        add(l,rel,compact?52:60,12);
        Button chal=btn("\uD83C\uDFC6  "+t("Challenge","\u099A\u09CD\u09AF\u09BE\u09B2\u09C7\u099E\u09CD\u099C"),0xFF4338CA,0xFF7C3AED,22);
        chal.setOnClickListener(v->{relaxed=false;pref.edit().putBoolean("relaxed",false).apply();sfx("tap");showMode();});
        add(l,chal,compact?52:60,10);
        Button daily=btn("\uD83D\uDCC5  "+t("Daily Puzzle","\u0986\u099C\u0995\u09C7\u09B0 \u09A7\u09BE\u0981\u09A7\u09BE")+"  \u2022  \uD83D\uDD25 "+streak(),0xFF7C3AED,0xFFDB2777,19);
        daily.setOnClickListener(v->showDaily());add(l,daily,compact?50:56,16);
        Button levels=btn("\uD83D\uDDFA  "+t("Levels","\u09B2\u09C7\u09AD\u09C7\u09B2")+"  "+completedLevels()+"/100  \u2B50 "+totalStars(),0xFF0EA5E9,0xFF6366F1,19);
        levels.setOnClickListener(v->showLevels());add(l,levels,compact?50:56,10);
        spacer(l,1f);
        setMainContent(bg,l,"home");
    }
    void showMode(){
        inGame=false;screen="mode";Bg bg=root();LinearLayout l=col(20);
        LinearLayout top=row();
        Button back=btn("\u2039",0xFF4338CA,0xFF6D28D9,26);back.setOnClickListener(v->{sfx("tap");showHome();});
        addW(top,back,0,50,0);top.getChildAt(0).getLayoutParams().width=dp(54);
        addW(top,text(relaxed?"\uD83D\uDE0C "+t("Relaxed","\u0986\u09B0\u09BE\u09AE"):"\uD83C\uDFC6 "+t("Challenge","\u099A\u09CD\u09AF\u09BE\u09B2\u09C7\u099E\u09CD\u099C"),22,Color.WHITE,true),1,50,8);
        add(l,top,50,10);
        add(l,text(t("Classic Sudoku","\u0995\u09CD\u09B2\u09BE\u09B8\u09BF\u0995 \u09B8\u09C1\u09A1\u09CB\u0995\u09C1"),30,Color.WHITE,true),44,30);
        add(l,text(relaxed?t("Take your time. Mistakes never end the game.","\u09B8\u09AE\u09AF\u09BC \u09A8\u09BF\u09A8\u0964 \u09AD\u09C1\u09B2\u09C7 \u0996\u09C7\u09B2\u09BE \u09B6\u09C7\u09B7 \u09B9\u09AF\u09BC \u09A8\u09BE\u0964")
                          :t("Three hearts. Three mistakes and the game ends.","\u09A4\u09BF\u09A8\u099F\u09BF \u09B9\u09C3\u09A6\u09AF\u09BC\u0964 \u09A4\u09BF\u09A8 \u09AD\u09C1\u09B2\u09C7\u0987 \u0996\u09C7\u09B2\u09BE \u09B6\u09C7\u09B7\u0964"),15,0xFFE0E7FF,false),28,4);
        int[][] cols={{0xFF22C55E,0xFF059669},{0xFF38BDF8,0xFF2563EB},{0xFFF59E0B,0xFFEA580C},{0xFFEC4899,0xFF9333EA}};
        String[] icons={"\uD83C\uDF31","\u2B50","\uD83D\uDD25","\uD83D\uDC51"};
        for(int d=0;d<4;d++){
            final int dd=d;
            Button b=btn(icons[d]+"  "+diffName(d)+"    \u2022    "+bestText(d),cols[d][0],cols[d][1],21);
            b.setOnClickListener(v->startNew(TYPE_CLASSIC,dd,1,""));
            add(l,b,78,d==0?26:14);
        }
        add(l,text(t("Daily and Levels use this mode too.","\u09A6\u09C8\u09A8\u09BF\u0995 \u0993 \u09B2\u09C7\u09AD\u09C7\u09B2\u09C7\u0993 \u098F\u0987 \u09AE\u09CB\u09A1 \u09AA\u09CD\u09B0\u09AF\u09CB\u099C\u09CD\u09AF\u0964"),13,0xFFC7D2FE,false),24,22);
        setMainContent(bg,scroll(l),"home");
    }
    String bestText(int d){int best=pref.getInt("best"+d,0);return best>0?"⏱ "+fmtTime(best):t("New","নতুন");}
    int completedLevels(){String s=pref.getString("levelStars","");int n=0;for(char c:s.toCharArray())if(c>'0')n++;return n;}
    int totalStars(){String s=pref.getString("levelStars","");int n=0;for(char c:s.toCharArray())if(c>='0'&&c<='3')n+=c-'0';return n;}
    int levelStars(int lv){String s=pref.getString("levelStars","");return lv-1<s.length()?s.charAt(lv-1)-'0':0;}

    void startNew(int tp,int diff,int lv,String date){
        ProgressDialog pd=new ProgressDialog(this);pd.setMessage(t("Creating puzzle…","ধাঁধা তৈরি হচ্ছে…"));pd.setCancelable(false);pd.show();
        exec.execute(()->{
            long seed;int d=diff;
            if(tp==TYPE_DAILY){
                String[] p=date.split("-");int y=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]),day=Integer.parseInt(p[2]);
                seed=SudokuEngine.dailySeed(y,m,day);d=SudokuEngine.dailyDifficulty(y,m,day);
            }else if(tp==TYPE_LEVEL){seed=SudokuEngine.levelSeed(lv);d=SudokuEngine.levelDifficulty(lv);}
            else seed=new Random().nextLong();
            final int dd=d;SudokuEngine.Puzzle puz=SudokuEngine.generate(dd,seed);
            runOnUiThread(()->{
                pd.dismiss();type=tp;difficulty=dd;level=lv;dailyDate=date;
                puzzle=puz.puzzle.clone();solution=puz.solution.clone();values=puzzle.clone();notes=new int[81];
                given=new boolean[81];for(int i=0;i<81;i++)given[i]=puzzle[i]!=0;
                selected=-1;mistakes=0;hintsUsed=0;elapsed=0;score=0;paused=false;gameOver=false;won=false;
                counted=false;rewarded=false;undoStack.clear();
                pref.edit().putInt("saveElapsed",0).apply();
                countPlayed();saveGame();sound.advanceAuto();showGame();
            });
        });
    }
    void countPlayed(){
        if(counted)return;counted=true;
        SharedPreferences.Editor e=pref.edit();
        e.putInt("played",pref.getInt("played",0)+1);
        e.putInt("playedD"+difficulty,pref.getInt("playedD"+difficulty,0)+1);
        e.putInt(relaxed?"playedRelaxed":"playedChallenge",pref.getInt(relaxed?"playedRelaxed":"playedChallenge",0)+1);
        e.apply();
    }
    String titleForGame(){
        if(type==TYPE_DAILY)return "📅 "+t("Daily","আজকের")+" • "+diffName(difficulty);
        if(type==TYPE_LEVEL)return "🗺 "+t("Level","লেভেল")+" "+level+" • "+diffName(difficulty);
        return diffName(difficulty)+" • "+(relaxed?t("Relaxed","আরাম"):t("Challenge","চ্যালেঞ্জ"));
    }
    Button iconBtn(String label,int c1,int c2,float sp){
        Button b=btn(label,c1,c2,sp);b.setBackground(grad(c1,c2,12,0));return b;
    }
    void showGame(){
        inGame=true;screen="game";
        boolean night=pref.getBoolean("night",false);
        BlueBg bg=new BlueBg(this,night);bg.setFitsSystemWindows(true);
        FrameLayout frame=new FrameLayout(this);
        LinearLayout l=col(12);gameContent=l;
        int screenW=getResources().getDisplayMetrics().widthPixels;
        int screenH=getResources().getDisplayMetrics().heightPixels;
        boolean compact=screenHdp()<720;
        // Row 1: game sounds | timer pill | night. The speaker toggles game
        // sounds ONLY — the background tune keeps playing either way.
        LinearLayout top=row();
        Button soundBtn=iconBtn(pref.getBoolean("gameSounds",true)?"\uD83D\uDD0A":"\uD83D\uDD07",0xFF2EC5F5,0xFF14A8E8,18);
        soundBtn.setContentDescription(t("Game sounds (tune keeps playing)","\u0996\u09C7\u09B2\u09BE\u09B0 \u09B6\u09AC\u09CD\u09A6 (\u09B8\u09C1\u09B0 \u099A\u09B2\u09A4\u09C7\u0987 \u09A5\u09BE\u0995\u09AC\u09C7)"));
        soundBtn.setOnClickListener(v->{
            boolean on=!pref.getBoolean("gameSounds",true);
            pref.edit().putBoolean("gameSounds",on).apply();sound.setGameSounds(on);
            soundBtn.setText(on?"\uD83D\uDD0A":"\uD83D\uDD07");
            if(on)sfx("tap");
        });
        addW(top,soundBtn,0,50,0);soundBtn.getLayoutParams().width=dp(52);
        timerText=text("\u25F7  "+fmtTime(elapsed),29,Color.WHITE,true);
        timerText.setBackground(grad(0xFF1393F6,0xFF0B7FE0,26,0));
        addW(top,timerText,1,56,14);
        Button nightBtn=iconBtn(night?"\uD83C\uDF19":"\u2600",0xFF2EC5F5,0xFF14A8E8,18);
        nightBtn.setOnClickListener(v->{pref.edit().putBoolean("night",!night).apply();sfx("tap");showGame();});
        addW(top,nightBtn,0,50,14);nightBtn.getLayoutParams().width=dp(52);
        add(l,top,56,0);
        // Row 2: SCORE centred | hearts (Challenge only; Relaxed shows nothing)
        LinearLayout row2=row();
        View leftSpace=new View(this);row2.addView(leftSpace,new LinearLayout.LayoutParams(dp(92),dp(48)));
        LinearLayout scoreCol=new LinearLayout(this);scoreCol.setOrientation(LinearLayout.VERTICAL);
        TextView scoreLabel=text(t("SCORE","\u09B8\u09CD\u0995\u09CB\u09B0"),15,0xFFFFE93B,true);
        scoreText=text(String.valueOf(score),23,0xFF0B63CE,true);
        scoreText.setBackground(grad(0xFFFFFFFF,0xFFF2FAFF,20,0));
        scoreCol.addView(scoreLabel,new LinearLayout.LayoutParams(-1,dp(21)));
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(dp(118),dp(38));slp.gravity=Gravity.CENTER_HORIZONTAL;
        scoreCol.addView(scoreText,slp);
        addW(row2,scoreCol,1,60,0);
        heartsText=text(heartsLabel(),19,Color.WHITE,true);heartsText.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        addW(row2,heartsText,0,48,0);heartsText.getLayoutParams().width=dp(92);
        add(l,row2,60,4);
        // slim row: back (pause popup) | coins | idea/hint | pause
        LinearLayout info=row();
        Button back=iconBtn("\u2039",0xFF0B63CE,0xFF083B7A,30);back.setContentDescription(t("Back","\u09AB\u09BF\u09B0\u09C7 \u09AF\u09BE\u09A8"));
        back.setOnClickListener(v->pauseGame());
        addW(info,back,0,42,0);back.getLayoutParams().width=dp(48);
        spacer(info,1f);
        coinText=text("\uD83E\uDE99 "+coins,15,0xFFFFE93B,true);
        LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(-2,dp(42));info.addView(coinText,clp);
        hintBtn=iconBtn("\uD83D\uDCA1 "+hintCount(),0xFF2EC5F5,0xFF14A8E8,17);
        hintBtn.setContentDescription(t("Hint","\u0987\u0999\u09CD\u0997\u09BF\u09A4"));
        hintBtn.setOnClickListener(v->hint());
        addW(info,hintBtn,0,42,10);hintBtn.getLayoutParams().width=dp(66);
        Button pause=iconBtn("\u275A\u275A",0xFF0B63CE,0xFF083B7A,14);pause.setOnClickListener(v->pauseGame());
        addW(info,pause,0,42,8);pause.getLayoutParams().width=dp(48);
        add(l,info,42,2);
        board=new BoardView(this);board.values=values;board.solution=solution;board.notes=notes;board.given=given;
        board.selected=selected;board.autoCheck=pref.getBoolean("autocheck",true);board.highlight=pref.getBoolean("highlight",true);board.paused=false;board.night=night;
        board.listener=idx->{if(paused||gameOver||won)return;selected=idx;board.selected=idx;sfx("tap");vibrate(8);board.invalidate();refreshPad();};
        int padH=compact?50:56;
        int reserved=dp(56+4+60+2+42+6+24+6+padH*2+8+24);
        int boardSize=SudokuEngine.boardSizePx(screenW-dp(24),screenH,reserved,dp(440));
        LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(boardSize,boardSize);blp.topMargin=dp(6);blp.gravity=Gravity.CENTER_HORIZONTAL;
        l.addView(board,blp);
        spacer(l,1f);
        msgText=text(t("Tap a cell, then a number","\u0998\u09B0 \u099B\u09C1\u0981\u09AF\u09BC\u09C7 \u09B8\u0982\u0996\u09CD\u09AF\u09BE \u09AC\u09C7\u099B\u09C7 \u09A8\u09BF\u09A8"),14,Color.WHITE,true);add(l,msgText,24,4);
        // one-hand yellow pad: centred, ~65% of screen width, 1-5 / 6-9+rubber
        int padWidth=SudokuEngine.padWidthPx(screenW);
        for(int r=0;r<2;r++){
            LinearLayout pad=row();
            for(int c=0;c<5;c++){
                if(r==1&&c==4){
                    EraserView er=new EraserView(this);
                    er.setOnClickListener(v->erase());addW(pad,er,1,padH,7);
                }else{
                    final int num=r*5+c+1;
                    Button b=iconBtn(String.valueOf(num),0xFFFFE93B,0xFFFFC400,26);b.setTextColor(0xFFC2540A);
                    b.setOnClickListener(v->place(num));numBtns[num]=b;addW(pad,b,1,padH,c==0?0:7);
                }
            }
            LinearLayout.LayoutParams plp=new LinearLayout.LayoutParams(padWidth,dp(padH));
            plp.topMargin=dp(r==0?6:7);plp.gravity=Gravity.CENTER_HORIZONTAL;
            l.addView(pad,plp);
        }
        frame.addView(l,new FrameLayout.LayoutParams(-1,-1));
        confetti=new ConfettiView(this);frame.addView(confetti,new FrameLayout.LayoutParams(-1,-1));
        pauseOverlay=buildPauseOverlay();pauseOverlay.setVisibility(View.GONE);
        frame.addView(pauseOverlay,new FrameLayout.LayoutParams(-1,-1));
        bg.addView(frame);setContentView(bg);refreshPad();
        if(paused)showPauseOverlay();
    }
    View buildPauseOverlay(){
        FrameLayout ov=new FrameLayout(this);
        ov.setBackgroundColor(0x59063A66);
        ov.setClickable(true);
        LinearLayout card=col(22);
        card.setBackground(grad(0xFFFFFFFF,0xFFEFF8FF,24,0));
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title=text("\u23F8  "+t("Paused","\u09AC\u09BF\u09B0\u09A4\u09BF"),26,0xFF0B63CE,true);
        add(card,title,40,2);
        pauseTimeText=text("",16,0xFF334155,true);add(card,pauseTimeText,28,4);
        Button play=btn("\u25B6  "+t("Play","\u0996\u09C7\u09B2\u09C1\u09A8"),0xFF22C55E,0xFF059669,20);
        play.setOnClickListener(v->resumeGame());add(card,play,60,16);
        Button restartB=btn("\u21BB  "+t("Restart","\u0986\u09AC\u09BE\u09B0 \u09B6\u09C1\u09B0\u09C1"),0xFF38BDF8,0xFF2563EB,17);
        restartB.setOnClickListener(v->{hidePauseOverlay();restart();});add(card,restartB,54,12);
        Button home=btn("\uD83C\uDFE0  "+t("Home","\u09B9\u09CB\u09AE"),0xFF334155,0xFF1E293B,18);
        home.setOnClickListener(v->{saveGame();hidePauseOverlay();showHome();});add(card,home,56,12);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(300),-2,Gravity.CENTER);
        lp.leftMargin=dp(24);lp.rightMargin=dp(24);
        ov.addView(card,lp);
        return ov;
    }
    void showPauseOverlay(){
        if(pauseOverlay==null)return;
        if(pauseTimeText!=null)pauseTimeText.setText(t("Time: ","\u09B8\u09AE\u09AF\u09BC: ")+fmtTime(elapsed));
        pauseOverlay.setVisibility(View.VISIBLE);pauseOverlay.setAlpha(0f);
        pauseOverlay.animate().alpha(1f).setDuration(180).start();
        if(Build.VERSION.SDK_INT>=31&&gameContent!=null){
            gameContent.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(18f,18f,Shader.TileMode.CLAMP));
        }
    }
    void hidePauseOverlay(){
        paused=false;
        if(pauseOverlay!=null)pauseOverlay.setVisibility(View.GONE);
        if(Build.VERSION.SDK_INT>=31&&gameContent!=null)gameContent.setRenderEffect(null);
        if(board!=null){board.paused=false;board.invalidate();}
    }
    void resumeGame(){elapsed=SudokuEngine.timerAfterResume(elapsed);hidePauseOverlay();sfx("tap");}
    int hintCount(){return hintsUsed==0?3:Math.max(0,coins/20);}
    String heartsLabel(){
        if(relaxed)return "";
        int left=Math.max(0,3-mistakes);StringBuilder sb=new StringBuilder();
        for(int i=0;i<left;i++)sb.append("\uD83D\uDC97");
        for(int i=left;i<3;i++)sb.append("\uD83E\uDD0D");
        return sb.toString();
    }
    String mistakeLabel(){return relaxed?"❌ "+mistakes:"❌ "+mistakes+"/3";}
    void refreshPad(){
        if(board!=null){board.values=values;board.notes=notes;board.selected=selected;board.invalidate();}
        if(scoreText!=null)scoreText.setText(String.valueOf(score));
        if(heartsText!=null)heartsText.setText(heartsLabel());
        if(hintBtn!=null)hintBtn.setText("\uD83D\uDCA1 "+hintCount());
        if(coinText!=null)coinText.setText("\uD83E\uDE99 "+coins);
        for(int n=1;n<=9;n++)if(numBtns[n]!=null){
            int correct=0;for(int i=0;i<81;i++)if(values[i]==n&&solution[i]==n)correct++;
            boolean done=correct>=9;
            numBtns[n].setText(done?"\u2713":String.valueOf(n));
            numBtns[n].setAlpha(done?.45f:1f);
        }
    }
    void snapshot(){undoStack.push(SudokuEngine.encode(values)+"|"+encodeNotes()+"|"+mistakes+"|"+score);if(undoStack.size()>200)undoStack.removeLast();}
    String encodeNotes(){StringBuilder s=new StringBuilder();for(int n:notes)s.append(String.format("%03x",n));return s.toString();}
    void decodeNotes(String s){notes=new int[81];for(int i=0;i<81&&i*3+3<=s.length();i++)notes[i]=Integer.parseInt(s.substring(i*3,i*3+3),16);}
    void undo(){
        if(undoStack.isEmpty()||paused||won)return;String[] p=undoStack.pop().split("\\|");
        values=SudokuEngine.decode(p[0]);decodeNotes(p[1]);mistakes=Integer.parseInt(p[2]);if(p.length>3)score=Integer.parseInt(p[3]);gameOver=false;
        sfx("erase");saveGame();refreshPad();
    }
    void erase(){
        if(selected<0||given[selected]||paused||won||gameOver)return;snapshot();values[selected]=0;notes[selected]=0;sfx("erase");saveGame();refreshPad();
    }
    void place(int n){
        if(paused||won||gameOver)return;
        if(selected<0){msgText.setText(t("Select a cell first","আগে একটি ঘর বেছে নিন"));return;}
        if(given[selected]){msgText.setText(t("That number is fixed","এই সংখ্যাটি স্থির"));return;}
        snapshot();
        boolean correct=n==solution[selected];
        values[selected]=n;notes[selected]=0;
        SharedPreferences.Editor e=pref.edit();
        e.putInt("placements",pref.getInt("placements",0)+1);
        if(correct)e.putInt("correctPlacements",pref.getInt("correctPlacements",0)+1);
        e.apply();
        if(correct){
            sfx("place");vibrate(18);board.triggerPop(selected);
            for(int peer:peers(selected))notes[peer]&=~(1<<n);
            score=SudokuEngine.applyScore(score,SudokuEngine.pointsCorrect(difficulty)+SudokuEngine.completionBonus(difficulty,checkCompletions(selected,n)));
            msgText.setText(t("Nice!","দারুণ!"));
        }else{
            mistakes++;score=SudokuEngine.applyScore(score,-SudokuEngine.mistakePenalty());sfx("wrong");wrongVibrate();board.triggerShake(selected);
            msgText.setText(t("Not quite — try again","ঠিক হয়নি — আবার চেষ্টা করুন"));
        }
        saveGame();refreshPad();
        if(isSolved())winGame();
        else if(!relaxed&&mistakes>=3)gameOverDialog();
    }
    List<Integer> peers(int idx){
        Set<Integer> s=new HashSet<>();int r=idx/9,c=idx%9;
        for(int i=0;i<9;i++){s.add(r*9+i);s.add(i*9+c);}
        for(int i=0;i<3;i++)for(int j=0;j<3;j++)s.add((r/3*3+i)*9+c/3*3+j);
        s.remove(idx);return new ArrayList<>(s);
    }
    int checkCompletions(int idx,int n){
        Set<Integer> sweep=new HashSet<>();int r=idx/9,c=idx%9;boolean done=false;
        boolean row=true,col=true,box=true,num=true;
        for(int i=0;i<9;i++){if(values[r*9+i]!=solution[r*9+i])row=false;if(values[i*9+c]!=solution[i*9+c])col=false;}
        for(int i=0;i<3;i++)for(int j=0;j<3;j++){int k=(r/3*3+i)*9+c/3*3+j;if(values[k]!=solution[k])box=false;}
        int cnt=0;for(int v:values)if(v==n)cnt++;num=cnt==9;
        if(row){for(int i=0;i<9;i++)sweep.add(r*9+i);done=true;}
        if(col){for(int i=0;i<9;i++)sweep.add(i*9+c);done=true;}
        if(box){for(int i=0;i<3;i++)for(int j=0;j<3;j++)sweep.add((r/3*3+i)*9+c/3*3+j);done=true;}
        if(num){for(int i=0;i<81;i++)if(values[i]==n)sweep.add(i);done=true;}
        if(done){board.triggerSweep(sweep);sfx("complete");vibrate(35);}
        int units=(row?1:0)+(col?1:0)+(box?1:0)+(num?1:0);
        return units;
    }
    boolean isSolved(){for(int i=0;i<81;i++)if(values[i]!=solution[i])return false;return true;}
    void hint(){
        if(paused||won||gameOver)return;
        int target=(selected>=0&&!given[selected]&&values[selected]!=solution[selected])?selected:-1;
        if(target<0){List<Integer> open=new ArrayList<>();for(int i=0;i<81;i++)if(values[i]!=solution[i])open.add(i);if(open.isEmpty())return;target=open.get(new Random().nextInt(open.size()));}
        int cost=hintsUsed==0?0:20;
        if(coins<cost){msgText.setText(t("Need 20 coins for a hint","ইঙ্গিতের জন্য ২০ কয়েন লাগবে"));sfx("wrong");return;}
        snapshot();coins-=cost;hintsUsed++;score=SudokuEngine.applyScore(score,-SudokuEngine.hintPenalty());selected=target;values[target]=solution[target];notes[target]=0;
        for(int peer:peers(target))notes[peer]&=~(1<<values[target]);
        pref.edit().putInt("coins",coins).putInt("coinsSpent",pref.getInt("coinsSpent",0)+cost).putInt("hints",pref.getInt("hints",0)+1).apply();
        sfx("hint");vibrate(25);board.triggerPop(target);checkCompletions(target,values[target]);
        msgText.setText(cost==0?t("Free hint used","ফ্রি ইঙ্গিত ব্যবহার হয়েছে"):t("Hint used (−20 coins)","ইঙ্গিত ব্যবহার হয়েছে (−২০ কয়েন)"));
        saveGame();refreshPad();if(isSolved())winGame();
    }
    void pauseGame(){
        if(won||gameOver)return;
        if(paused){resumeGame();return;}
        paused=true;elapsed=SudokuEngine.timerAfterPause(elapsed);saveGame();sfx("tap");showPauseOverlay();
    }
    void restart(){
        values=puzzle.clone();notes=new int[81];mistakes=0;hintsUsed=0;elapsed=SudokuEngine.timerAfterRestart();score=0;paused=false;gameOver=false;won=false;undoStack.clear();selected=-1;
        pref.edit().putInt("saveElapsed",0).apply();
        saveGame();showGame();
    }
    void gameOverDialog(){
        gameOver=true;saveGame();sfx("wrong");vibrate(160);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("💔 "+t("Game Over","খেলা শেষ"))
            .setMessage(t("Three mistakes in Challenge mode.","চ্যালেঞ্জ মোডে তিনটি ভুল হয়েছে।"))
            .setPositiveButton(t("Retry","আবার চেষ্টা"),(d,w)->restart())
            .setNegativeButton(t("Home","হোম"),(d,w)->showHome());
        if(coins>=50)b.setNeutralButton(t("Extra life −50 🪙","অতিরিক্ত সুযোগ −৫০ 🪙"),(d,w)->{
            coins-=50;mistakes=2;gameOver=false;
            pref.edit().putInt("coins",coins).putInt("coinsSpent",pref.getInt("coinsSpent",0)+50).apply();
            saveGame();refreshPad();msgText.setText(t("Extra life! One mistake left.","অতিরিক্ত সুযোগ! আর একটি ভুল বাকি।"));
        });
        b.show();
    }
    void winGame(){
        if(won)return;won=true;score=SudokuEngine.applyScore(score,SudokuEngine.winBonus(difficulty,mistakes,hintsUsed,elapsed));
        int stars=SudokuEngine.starsFor(mistakes,hintsUsed,elapsed,difficulty);
        int reward=rewarded?0:SudokuEngine.coinReward(difficulty,mistakes,hintsUsed,type==TYPE_DAILY,type==TYPE_LEVEL);
        rewarded=true;coins+=reward;
        SharedPreferences.Editor e=pref.edit();e.putInt("coins",coins);
        e.putInt("coinsEarned",pref.getInt("coinsEarned",0)+reward);
        e.putInt("won",pref.getInt("won",0)+1);
        e.putInt("wonD"+difficulty,pref.getInt("wonD"+difficulty,0)+1);
        e.putInt(relaxed?"wonRelaxed":"wonChallenge",pref.getInt(relaxed?"wonRelaxed":"wonChallenge",0)+1);
        int best=pref.getInt("best"+difficulty,0);if(best==0||elapsed<best)e.putInt("best"+difficulty,elapsed);
        e.putLong("totalWinTime",pref.getLong("totalWinTime",0)+elapsed);
        if(type==TYPE_LEVEL){
            char[] arr=new char[100];Arrays.fill(arr,'0');String old=pref.getString("levelStars","");
            for(int i=0;i<Math.min(100,old.length());i++)arr[i]=old.charAt(i);
            if(stars>arr[level-1]-'0')arr[level-1]=(char)('0'+stars);
            e.putString("levelStars",new String(arr));
            e.putInt("unlockedLevel",Math.max(pref.getInt("unlockedLevel",1),Math.min(100,level+1)));
        }
        if(type==TYPE_DAILY&&!dailyDate.isEmpty()){
            Set<String> done=new HashSet<>(pref.getStringSet("dailyDone",new HashSet<>()));
            if(!done.contains(dailyDate)){
                done.add(dailyDate);e.putStringSet("dailyDone",done);
                long today=epochDay(dailyDate);long last=pref.getLong("lastDailyEpoch",-9999);
                int[] st=SudokuEngine.streakUpdate(pref.getInt("streak",0),pref.getInt("bestStreak",0),last,today);
                e.putInt("streak",st[0]);e.putInt("bestStreak",st[1]);e.putLong("lastDailyEpoch",today);
            }
        }
        // score statistics + win history for honest delta badges (last 7 days vs earlier)
        int prevBestScore=pref.getInt("bestScore",0);
        if(score>prevBestScore)e.putInt("bestScore",score);
        if(mistakes==0)e.putInt("noMistakeWins",pref.getInt("noMistakeWins",0)+1);
        long nowMs=System.currentTimeMillis();
        String hist=pref.getString("winHistory","");
        String entry=nowMs+","+score+","+elapsed+","+(mistakes==0?1:0);
        hist=hist.isEmpty()?entry:hist+";"+entry;
        String[] parts=hist.split(";");if(parts.length>400){StringBuilder sb=new StringBuilder();for(int i=parts.length-400;i<parts.length;i++){if(sb.length()>0)sb.append(";");sb.append(parts[i]);}hist=sb.toString();}
        e.putString("winHistory",hist);
        e.remove("save");e.putInt("saveElapsed",0);e.apply();refreshPad();
        sfx("win");vibrate(120);if(confetti!=null)confetti.burst();
        handler.postDelayed(()->{
            String starStr=stars==3?"★★★":stars==2?"★★☆":"★☆☆";
            AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("🏆 "+t("You Win!","আপনি জিতেছেন!"))
                .setMessage(starStr+"\n"+t("SCORE","\u09B8\u09CD\u0995\u09CB\u09B0")+" "+score+"\n\u23F1 "+fmtTime(elapsed)+"  \u2022  \u274C "+mistakes+"  \u2022  \uD83D\uDCA1 "+hintsUsed+"\n\uD83E\uDE99 +"+reward)
                .setNegativeButton(t("Home","হোম"),(d,w)->showHome());
            if(type==TYPE_LEVEL&&level<100)b.setPositiveButton(t("Next Level","পরের লেভেল"),(d,w)->startNew(TYPE_LEVEL,0,level+1,""));
            else if(type==TYPE_DAILY)b.setPositiveButton(t("Levels","লেভেল"),(d,w)->showLevels());
            else b.setPositiveButton(t("New Game","নতুন খেলা"),(d,w)->startNew(TYPE_CLASSIC,difficulty,1,""));
            b.setCancelable(false);b.show();
        },900);
    }
    long epochDay(String date){
        String[] p=date.split("-");Calendar c=Calendar.getInstance();c.clear();
        c.set(Integer.parseInt(p[0]),Integer.parseInt(p[1])-1,Integer.parseInt(p[2]));
        return c.getTimeInMillis()/86400000L;
    }
    void saveGame(){
        if(puzzle==null||won)return;
        String s=String.join("|","1",String.valueOf(type),String.valueOf(difficulty),String.valueOf(level),relaxed?"1":"0",
            SudokuEngine.encode(puzzle),SudokuEngine.encode(solution),SudokuEngine.encode(values),encodeNotes(),
            String.valueOf(mistakes),String.valueOf(hintsUsed),String.valueOf(elapsed),dailyDate,counted?"1":"0",rewarded?"1":"0",String.valueOf(selected),String.valueOf(score));
        pref.edit().putString("save",s).putInt("coins",coins).putInt("saveElapsed",elapsed).apply();
    }
    boolean loadGame(){
        try{
            String[] p=pref.getString("save","").split("\\|",-1);if(p.length<16)return false;
            type=Integer.parseInt(p[1]);difficulty=Integer.parseInt(p[2]);level=Integer.parseInt(p[3]);relaxed=p[4].equals("1");
            puzzle=SudokuEngine.decode(p[5]);solution=SudokuEngine.decode(p[6]);values=SudokuEngine.decode(p[7]);decodeNotes(p[8]);
            mistakes=Integer.parseInt(p[9]);hintsUsed=Integer.parseInt(p[10]);
            elapsed=SudokuEngine.timerAfterContinue(Integer.parseInt(p[11]),pref.getInt("saveElapsed",0));
            dailyDate=p[12];
            counted=p[13].equals("1");rewarded=p[14].equals("1");selected=Integer.parseInt(p[15]);
            given=new boolean[81];for(int i=0;i<81;i++)given[i]=puzzle[i]!=0;
            if(p.length>16)score=Integer.parseInt(p[16]);
            else{score=0;for(int i=0;i<81;i++)if(!given[i]&&values[i]!=0&&values[i]==solution[i])score+=SudokuEngine.pointsCorrect(difficulty);}
            paused=false;won=false;gameOver=!relaxed&&mistakes>=3;undoStack.clear();coins=pref.getInt("coins",coins);
            return true;
        }catch(Exception e){return false;}
    }

    String todayStr(){return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());}
    void header(LinearLayout l,String title){
        LinearLayout top=row();
        Button back=btn("‹",0xFF4338CA,0xFF6D28D9,26);back.setOnClickListener(v->showHome());
        addW(top,back,0,50,0);top.getChildAt(0).getLayoutParams().width=dp(52);
        addW(top,text(title,24,Color.WHITE,true),1,50,8);
        addW(top,text("🪙 "+coins,16,0xFFFDE68A,true),0,50,8);
        add(l,top,50,6);
    }
    void modeChips(LinearLayout l,Runnable refresh){
        LinearLayout rr=row();
        Button rel=btn("😌 "+t("Relaxed","আরাম"),relaxed?0xFFF59E0B:0xFF3730A3,relaxed?0xFFEC4899:0xFF4338CA,15);
        Button chal=btn("🏆 "+t("Challenge","চ্যালেঞ্জ"),!relaxed?0xFFF59E0B:0xFF3730A3,!relaxed?0xFFEC4899:0xFF4338CA,15);
        rel.setOnClickListener(v->{relaxed=true;pref.edit().putBoolean("relaxed",true).apply();refresh.run();});
        chal.setOnClickListener(v->{relaxed=false;pref.edit().putBoolean("relaxed",false).apply();refresh.run();});
        addW(rr,rel,1,48,0);addW(rr,chal,1,48,10);add(l,rr,48,12);
    }
    void showDaily(){
        inGame=false;screen="daily";Bg bg=root();LinearLayout l=col(18);header(l,"📅 "+t("Daily Puzzle","আজকের ধাঁধা"));modeChips(l,()->showDaily());
        Calendar cal=Calendar.getInstance();int year=cal.get(Calendar.YEAR),month=cal.get(Calendar.MONTH),today=cal.get(Calendar.DAY_OF_MONTH);
        String todayS=todayStr();Set<String> done=pref.getStringSet("dailyDone",new HashSet<>());
        add(l,text("🔥 "+t("Streak","ধারাবাহিকতা")+": "+streak()+"   •   "+t("Best","সেরা")+": "+pref.getInt("bestStreak",0),18,0xFFFDE68A,true),34,14);
        String monthName=new SimpleDateFormat("MMMM yyyy",bn?new Locale("bn"):Locale.US).format(cal.getTime());
        add(l,text(monthName,20,Color.WHITE,true),32,8);
        Calendar first=Calendar.getInstance();first.clear();first.set(year,month,1);
        int startDow=(first.get(Calendar.DAY_OF_WEEK)+5)%7;int days=first.getActualMaximum(Calendar.DAY_OF_MONTH);
        String[] dow=bn?new String[]{"সো","ম","বু","বৃ","শু","শ","র"}:new String[]{"Mo","Tu","We","Th","Fr","Sa","Su"};
        LinearLayout hr=row();for(String d:dow)addW(hr,text(d,13,0xFFC7D2FE,true),1,26,2);add(l,hr,26,8);
        int cellNum=0;
        for(int r=0;r<6;r++){
            LinearLayout rr=row();boolean any=false;
            for(int c=0;c<7;c++){
                int day=cellNum-startDow+1;cellNum++;
                if(day<1||day>days){addW(rr,text("",14,Color.WHITE,false),1,48,3);continue;}
                any=true;String ds=String.format(Locale.US,"%04d-%02d-%02d",year,month+1,day);
                boolean isDone=done.contains(ds),isToday=day==today;
                Button b=btn((isDone?"✓":String.valueOf(day)),isToday?0xFFF59E0B:(isDone?0xFF22C55E:0xFF3730A3),isToday?0xFFEC4899:(isDone?0xFF059669:0xFF4338CA),15);
                b.setMinHeight(dp(48));
                if(day<=today)b.setOnClickListener(v->startNew(TYPE_DAILY,0,1,ds));else b.setAlpha(.35f);
                addW(rr,b,1,48,3);
            }
            if(any)add(l,rr,48,5);
        }
        Button play=btn(done.contains(todayS)?"✓ "+t("Today completed — play again","আজ সম্পন্ন — আবার খেলুন"):"▶ "+t("Play today's puzzle","আজকের ধাঁধা খেলুন"),0xFF7C3AED,0xFFDB2777,18);
        play.setOnClickListener(v->startNew(TYPE_DAILY,0,1,todayS));add(l,play,62,16);
        add(l,text(t("A new puzzle every day. Finish it to grow your streak!","প্রতিদিন নতুন ধাঁধা। শেষ করে ধারাবাহিকতা বাড়ান!"),14,0xFFE0E7FF,false),36,10);
        setMainContent(bg,scroll(l),"home");
    }
    void showLevels(){
        inGame=false;screen="levels";Bg bg=root();LinearLayout l=col(18);header(l,"🗺 "+t("Levels","লেভেল"));modeChips(l,()->showLevels());
        int unlocked=pref.getInt("unlockedLevel",1);
        add(l,text("⭐ "+totalStars()+"/300   •   "+t("Unlocked","খোলা")+": "+unlocked+"/100",17,0xFFFDE68A,true),32,12);
        for(int r=0;r<20;r++){
            LinearLayout rr=row();
            for(int c=0;c<5;c++){
                final int lv=r*5+c+1;int st=levelStars(lv);boolean open=lv<=unlocked;
                String label=open?lv+"\n"+(st==3?"★★★":st==2?"★★☆":st==1?"★☆☆":"☆☆☆"):"🔒";
                int d=SudokuEngine.levelDifficulty(lv);
                int[][] cols={{0xFF22C55E,0xFF059669},{0xFF38BDF8,0xFF2563EB},{0xFFF59E0B,0xFFEA580C},{0xFFEC4899,0xFF9333EA}};
                Button b=btn(label,open?cols[d][0]:0xFF334155,open?cols[d][1]:0xFF1E293B,14);
                if(open)b.setOnClickListener(v->startNew(TYPE_LEVEL,0,lv,""));else b.setAlpha(.55f);
                addW(rr,b,1,62,c==0?0:7);
            }
            add(l,rr,62,7);
        }
        setMainContent(bg,scroll(l),"home");
    }
    int statCardH(){int h=screenHdp();return h<760?46:(h<840?54:64);}
    void growCard(LinearLayout l,String icon,String label,String value,String badge,boolean badgeGood){
        int cardH=statCardH();boolean compact=cardH<54;
        LinearLayout card=row();
        card.setBackground(grad(0xFF24336B,0xFF1E2C5C,16,0xFF2A4BD8));card.setPadding(dp(14),dp(4),dp(14),dp(4));
        TextView ic=text(icon,compact?19:22,0xFFFFE93B,true);ic.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ilp=new LinearLayout.LayoutParams(dp(34),dp(cardH-8));card.addView(ic,ilp);
        TextView lab=text(label,compact?14:16,Color.WHITE,true);
        lab.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);lab.setSingleLine(true);
        lab.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addW(card,lab,1,cardH-8,4);
        if(badge!=null&&!badge.isEmpty()){
            TextView b=text(badge,12,Color.WHITE,true);b.setSingleLine(true);
            b.setBackground(grad(badgeGood?0xFF12C46B:0xFFF0445E,badgeGood?0xFF0DA85A:0xFFD92D45,8,0));
            b.setPadding(dp(7),dp(2),dp(7),dp(2));
            LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-2,dp(26));blp.leftMargin=dp(6);blp.gravity=Gravity.CENTER_VERTICAL;
            card.addView(b,blp);
        }
        TextView val=text(value,compact?20:24,0xFFFFE93B,true);
        val.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);val.setSingleLine(true);
        LinearLayout.LayoutParams vlp=new LinearLayout.LayoutParams(-2,dp(cardH-8));vlp.leftMargin=dp(8);
        card.addView(val,vlp);
        add(l,card,cardH,compact?6:7);
    }
    void statMini(LinearLayout parent,String label,String value){
        int h=screenHdp()<760?40:(screenHdp()<840?46:52);
        LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);
        cell.setBackground(grad(0xFF24336B,0xFF1E2C5C,14,0xFF2A4BD8));cell.setPadding(dp(12),dp(3),dp(12),dp(3));
        TextView a=text(label,12,0xFFB9C8FF,true);a.setGravity(Gravity.START);a.setSingleLine(true);
        a.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView b=text(value,15,0xFFFFE93B,true);b.setGravity(Gravity.START);b.setSingleLine(true);
        cell.addView(a,new LinearLayout.LayoutParams(-1,dp(h/2-2)));
        cell.addView(b,new LinearLayout.LayoutParams(-1,dp(h/2-2)));
        addW(parent,cell,1,h,0);
    }
    void statCard(LinearLayout l,String label,String value){
        LinearLayout rr=row();rr.setBackground(grad(0xFFF2F7FC,0xFFEDF4FB,16,0));rr.setPadding(dp(16),dp(8),dp(16),dp(8));
        TextView a=text(label,15,0xFF334155,true);a.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);addW(rr,a,1,42,0);
        TextView b=text(value,16,0xFF0B63CE,true);b.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);addW(rr,b,1,42,8);
        add(l,rr,58,8);
    }
    void showStats(){
        inGame=false;screen="stats";
        BlueBg bg=new BlueBg(this,pref.getBoolean("night",true));bg.setFitsSystemWindows(true);
        LinearLayout l=col(20);
        boolean compact=screenHdp()<760;
        add(l,text(t("Statistics","\u09AA\u09B0\u09BF\u09B8\u0982\u0996\u09CD\u09AF\u09BE\u09A8"),compact?26:32,Color.WHITE,true),compact?38:48,2);
        int played=pref.getInt("played",0),wonN=pref.getInt("won",0);
        int bestScore=pref.getInt("bestScore",0),noMistake=pref.getInt("noMistakeWins",0);
        long total=pref.getLong("totalWinTime",0);
        int bestTime=0;for(int d=0;d<4;d++){int b=pref.getInt("best"+d,0);if(b>0&&(bestTime==0||b<bestTime))bestTime=b;}
        int avgTime=wonN>0?(int)(total/wonN):0;
        long cutoff=System.currentTimeMillis()-7L*86400000L;
        int recentWins=0,recentNoMistake=0,recentBestScore=0,earlierBestScore=0,recentBestTime=0,earlierBestTime=0,earlierWins=0;
        long recentTimeSum=0,earlierTimeSum=0;
        String hist=pref.getString("winHistory","");
        if(!hist.isEmpty())for(String e:hist.split(";")){
            try{String[] f=e.split(",");long when=Long.parseLong(f[0]);int sc=Integer.parseInt(f[1]);int tm=Integer.parseInt(f[2]);boolean nm=f[3].equals("1");
            if(when>=cutoff){recentWins++;if(nm)recentNoMistake++;recentBestScore=Math.max(recentBestScore,sc);recentTimeSum+=tm;if(recentBestTime==0||tm<recentBestTime)recentBestTime=tm;}
            else{earlierWins++;earlierBestScore=Math.max(earlierBestScore,sc);earlierTimeSum+=tm;if(earlierBestTime==0||tm<earlierBestTime)earlierBestTime=tm;}
            }catch(Exception ignored){}
        }
        boolean hasHist=recentWins+earlierWins>0;
        growCard(l,"\uD83C\uDFAE",t("Games Played","\u0996\u09C7\u09B2\u09BE \u09B9\u09AF\u09BC\u09C7\u099B\u09C7"),
            SudokuEngine.formatStatCount(played)+" \u2022 "+SudokuEngine.winPercent(played,wonN)+"%","",true);
        growCard(l,"\uD83D\uDC51",t("Games Won","\u099C\u09BF\u09A4\u09C7\u099B\u09C7\u09A8"),SudokuEngine.formatStatCount(wonN),hasHist&&recentWins>0?"\u25B2"+recentWins:"",true);
        growCard(l,"\u2B50",t("Best Score","\u09B8\u09C7\u09B0\u09BE \u09B8\u09CD\u0995\u09CB\u09B0"),SudokuEngine.formatStatCount(bestScore),
            hasHist&&recentBestScore>earlierBestScore?"\u25B2"+(recentBestScore-earlierBestScore):"",true);
        growCard(l,"\uD83D\uDEA9",t("Wins with No Mistakes","\u09AD\u09C1\u09B2 \u099B\u09BE\u09A1\u09BC\u09BE \u099C\u09AF\u09BC"),SudokuEngine.formatStatCount(noMistake),
            hasHist&&recentNoMistake>0?"\u25B2"+recentNoMistake:"",true);
        int btDelta=(earlierBestTime>0&&recentBestTime>0)?earlierBestTime-recentBestTime:0;
        growCard(l,"\u23F1",t("Best Time","\u09B8\u09C7\u09B0\u09BE \u09B8\u09AE\u09AF\u09BC"),SudokuEngine.formatStatTime(bestTime),
            btDelta!=0?(btDelta>0?"\u25B2":"\u25BC")+fmtTime(Math.abs(btDelta)):"",btDelta>0);
        int avgDelta=(earlierWins>0&&recentWins>0)?(int)(earlierTimeSum/earlierWins-recentTimeSum/recentWins):0;
        growCard(l,"\uD83D\uDD50",t("Average Time","\u0997\u09A1\u09BC \u09B8\u09AE\u09AF\u09BC"),SudokuEngine.formatStatTime(avgTime),
            avgDelta!=0?(avgDelta>0?"\u25B2":"\u25BC")+fmtTime(Math.abs(avgDelta)):"",avgDelta>0);
        // deeper stats as compact two-column grid so the page fits one screen
        int placements=pref.getInt("placements",0),correct=pref.getInt("correctPlacements",0);
        String[][] mini={
            {t("Accuracy","\u09A8\u09BF\u09B0\u09CD\u09AD\u09C1\u09B2\u09A4\u09BE"),placements>0?(correct*100/placements)+"%":"--"},
            {"\uD83D\uDCC5 "+t("Daily done","\u09A6\u09C8\u09A8\u09BF\u0995 \u09B8\u09AE\u09CD\u09AA\u09A8\u09CD\u09A8"),String.valueOf(pref.getStringSet("dailyDone",new HashSet<>()).size())},
            {"\uD83D\uDD25 "+t("Streak","\u09A7\u09BE\u09B0\u09BE\u09AC\u09BE\u09B9\u09BF\u0995\u09A4\u09BE"),streak()+" / "+pref.getInt("bestStreak",0)},
            {"\uD83E\uDE99 "+t("Coins","\u0995\u09AF\u09BC\u09C7\u09A8"),String.valueOf(coins)},
            {"\uD83D\uDCA1 "+t("Hints","\u0987\u0999\u09CD\u0997\u09BF\u09A4"),String.valueOf(pref.getInt("hints",0))},
            {"\u2B50 "+t("Level stars","\u09B2\u09C7\u09AD\u09C7\u09B2 \u09A4\u09BE\u09B0\u09BE"),totalStars()+"/300"}
        };
        for(int i=0;i<mini.length;i+=2){
            LinearLayout rr=row();
            statMini(rr,mini[i][0],mini[i][1]);
            View gap=new View(this);rr.addView(gap,new LinearLayout.LayoutParams(dp(10),1));
            statMini(rr,mini[i+1][0],mini[i+1][1]);
            add(l,rr,screenHdp()<760?40:(screenHdp()<840?46:52),compact?6:8);
        }
        setMainContent(bg,l,"stats");
    }
    void toggleRow(LinearLayout l,String label,String key,boolean def,Runnable after){
        LinearLayout rr=row();rr.setBackground(grad(0xFF312E81,0xFF581C87,16,0xFF818CF8));rr.setPadding(dp(14),dp(6),dp(10),dp(6));
        TextView a=text(label,16,Color.WHITE,true);a.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);addW(rr,a,1,50,0);
        boolean on=pref.getBoolean(key,def);
        Button b=btn(on?t("ON","চালু"):t("OFF","বন্ধ"),on?0xFF22C55E:0xFF475569,on?0xFF059669:0xFF334155,15);
        b.setOnClickListener(v->{pref.edit().putBoolean(key,!on).apply();if(after!=null)after.run();sfx("tap");showSettings();});
        addW(rr,b,0,50,8);b.getLayoutParams().width=dp(92);add(l,rr,62,8);
    }
    void showSettings(){
        inGame=false;screen="settings";Bg bg=root();LinearLayout l=col(18);header(l,"⚙ "+t("Settings","সেটিংস"));
        LinearLayout lang=row();lang.setBackground(grad(0xFF312E81,0xFF581C87,16,0xFF818CF8));lang.setPadding(dp(14),dp(6),dp(10),dp(6));
        TextView a=text("🌐 "+t("Language","ভাষা"),16,Color.WHITE,true);a.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);addW(lang,a,1,50,0);
        Button lb=btn(bn?"বাংলা":"English",0xFFF59E0B,0xFFEC4899,15);
        lb.setOnClickListener(v->{bn=!bn;pref.edit().putBoolean("bn",bn).apply();showSettings();});
        addW(lang,lb,0,50,8);lb.getLayoutParams().width=dp(110);add(l,lang,62,12);
        toggleRow(l,"🔊 "+t("Game sounds","খেলার শব্দ"),"gameSounds",true,()->sound.setGameSounds(pref.getBoolean("gameSounds",true)));
        LinearLayout tuneRow=row();tuneRow.setBackground(grad(0xFF312E81,0xFF581C87,16,0xFF818CF8));tuneRow.setPadding(dp(14),dp(6),dp(10),dp(6));
        TextView ta=text("🎵 "+t("Tune","সুর"),16,Color.WHITE,true);ta.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);addW(tuneRow,ta,1,50,0);
        Button tb=btn(tuneLabel(SudokuEngine.normalizeTune(pref.getString("tune","auto"))),0xFFF59E0B,0xFFEC4899,15);
        tb.setOnClickListener(v->{sfx("tap");showMore();});
        addW(tuneRow,tb,0,50,8);tb.getLayoutParams().width=dp(110);add(l,tuneRow,62,8);
        toggleRow(l,"📳 "+t("Vibration","কম্পন"),"vib",true,null);
        toggleRow(l,"✓ "+t("Auto-check mistakes","ভুল স্বয়ংক্রিয় দেখান"),"autocheck",true,null);
        toggleRow(l,"✦ "+t("Highlight row / column / box","সারি / কলাম / বাক্স দেখান"),"highlight",true,null);
        add(l,text("Sudoku Pro v1.0.0\n"+t("Offline • No ads • No permissions","অফলাইন • বিজ্ঞাপন নেই • অনুমতি লাগে না"),14,0xFFC7D2FE,false),48,20);
        setMainContent(bg,scroll(l),"more");
    }
    void showHow(){
        inGame=false;screen="how";Bg bg=root();LinearLayout l=col(18);header(l,"❓ "+t("How to Play","কীভাবে খেলবেন"));
        String body=bn?
            "প্রতিটি সারি, কলাম এবং ৩×৩ বাক্সে ১ থেকে ৯ পর্যন্ত প্রতিটি সংখ্যা ঠিক একবার করে বসাতে হবে।\n\n"+
            "• একটি খালি ঘর ছুঁয়ে নিচের প্যাড থেকে সংখ্যা বেছে নিন।\n"+
            "• রাবার দিয়ে ভুল সংখ্যা মুছুন।\n"+
            "• 💡 প্রথম ইঙ্গিত ফ্রি, পরের ইঙ্গিত ২০ কয়েন।\n"+
            "• 😌 আরাম মোডে ভুলে খেলা শেষ হয় না।\n"+
            "• 🏆 চ্যালেঞ্জ মোডে ৩টি ভুলেই খেলা শেষ — ৫০ কয়েনে অতিরিক্ত সুযোগ নেওয়া যায়।\n"+
            "• 📅 প্রতিদিনের ধাঁধা শেষ করে ধারাবাহিকতা বাড়ান।\n"+
            "• 🗺 লেভেল শেষ করে তারা ও কয়েন জিতুন, পরের লেভেল খুলুন।\n\n"+
            "ধীরে ভাবুন — প্রতিটি ধাঁধার একটিই সমাধান আছে।":
            "Fill every row, column and 3×3 box with the numbers 1–9, each exactly once.\n\n"+
            "• Tap an empty cell, then tap a number on the pad.\n"+
            "• Use the rubber beside 9 to erase a number.\n"+
            "• 💡 First hint is free; later hints cost 20 coins.\n"+
            "• 😌 Relaxed mode never ends on mistakes.\n"+
            "• 🏆 Challenge mode ends after 3 mistakes — buy an extra life for 50 coins.\n"+
            "• 📅 Finish the daily puzzle to grow your streak.\n"+
            "• 🗺 Clear levels for stars and coins and unlock the next.\n\n"+
            "Think slowly — every puzzle has exactly one solution.";
        TextView v=text(body,17,Color.WHITE,false);v.setGravity(Gravity.START);v.setLineSpacing(dp(6),1f);
        v.setBackground(grad(0xFF312E81,0xFF581C87,18,0xFF818CF8));v.setPadding(dp(18),dp(18),dp(18),dp(18));
        add(l,v,0,14);
        Button play=btn("▶ "+t("Play Easy","সহজ খেলুন"),0xFF22C55E,0xFF059669,18);
        play.setOnClickListener(x->startNew(TYPE_CLASSIC,0,1,""));add(l,play,60,16);
        setMainContent(bg,scroll(l),"more");
    }
    void handleBack(){
        switch(SudokuEngine.backAction(screen,inGame)){
            case SudokuEngine.BACK_PAUSE_POPUP: pauseGame(); break;
            case SudokuEngine.BACK_SKIP_OPENING:
                if(!splashDone){splashDone=true;showHome();} break;
            case SudokuEngine.BACK_HOME: showHome(); break;
            default: finish(); break;
        }
    }
    @Override public void onBackPressed(){handleBack();}
}
