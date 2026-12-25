package com.sudoku.pro;
import android.content.*;
import android.media.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.util.*;

/**
 * v1.6 audio, rebuilt after the v1.4/v1.5 background tune stayed silent on
 * device. The old design streamed synthesized PCM from a daemon
 * thread into an AudioTrack (USAGE_GAME): several silent-failure points
 * (thread/track death, blocking write, inherited mute) with no error ever
 * surfaced, and ensurePlaying() trusted a possibly-dead "running" flag.
 *
 * Now: original tune loops are bundled WAV assets (tools/make_tunes.py,
 * RMS 0.10 / peak ~0.45, verified with ffmpeg) played by MediaPlayer with
 * USAGE_MEDIA / CONTENT_TYPE_MUSIC on STREAM_MUSIC, looping, with audio
 * focus. Selecting a tune plays a soft confirmation chime first, so the
 * audio path is audibly proven on the tap itself. SFX use SoundPool.
 * No network, no permissions. Tune plays only in foreground and tune not
 * Off — and nothing else can silently block it after selection.
 *
 * v1.7: game sounds (SFX) and the background tune are independent controls,
 * so game sounds can be off while the tune keeps playing.
 * setGameSounds() only gates SoundPool effects; it never pauses, stops or
 * restarts the tune. Tune Off likewise never touches game sounds. The
 * confirmation chime belongs to tune selection and plays even when game
 * sounds are off, so he can always verify the tune he tapped.
 */
public final class SoundFx {
    private static final String TAG="SudokuProAudio";
    private Context ctx;
    private volatile boolean gameSounds=true,foreground=true,focusPaused=false;
    private volatile String tune="auto";
    private int autoIndex=0;
    private MediaPlayer player; private String playerTune=null;
    private MediaPlayer chimePlayer;
    private SoundPool pool; private final Map<String,Integer> sfxIds=new HashMap<>();
    private final Set<Integer> sfxReady=new HashSet<>();
    private AudioManager audioManager; private AudioFocusRequest focusRequest;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private int retryCount=0;
    private final Runnable autoRotate=new Runnable(){public void run(){
        synchronized(SoundFx.this){
            if("auto".equals(tune)&&SudokuEngine.tuneShouldPlay(tune,foreground)){
                autoIndex=SudokuEngine.nextAutoIndex(autoIndex);startMusicLocked(true);
            }
        }
        scheduleAuto();
    }};
    private void scheduleAuto(){handler.removeCallbacks(autoRotate);handler.postDelayed(autoRotate,45000);}

    public synchronized void init(Context context,boolean gameSoundsOn,String tuneName){
        ctx=context.getApplicationContext();
        gameSounds=gameSoundsOn;tune=SudokuEngine.normalizeTune(tuneName);foreground=true;
        audioManager=(AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
        loadSfx();
        if(SudokuEngine.tuneShouldPlay(tune,foreground))startMusicLocked(false);
        scheduleAuto();
    }
    /** Legacy entry kept so nothing breaks if called without a Context. */
    public synchronized void init(boolean gameSoundsOn,String tuneName){gameSounds=gameSoundsOn;tune=SudokuEngine.normalizeTune(tuneName);}
    /** Game-sounds switch: gates SFX only, never the background tune. */
    public synchronized void setGameSounds(boolean on){gameSounds=on;}
    public synchronized boolean isGameSounds(){return gameSounds;}
    public synchronized String getTune(){return tune;}
    public synchronized String getCurrentTune(){return SudokuEngine.resolveTune(tune,autoIndex);}
    /** Selecting a tune always (re)starts playback and chimes, unless Off. */
    public synchronized void setTune(String name){
        tune=SudokuEngine.normalizeTune(name);retryCount=0;
        if("off".equals(tune)){pauseMusicLocked();return;}
        // No master mute exists any more: a tune tap always plays + chimes,
        // whatever the game-sounds switch says.
        startMusicLocked(true);
        chime();
        scheduleAuto();
    }
    public synchronized void advanceAuto(){
        if(!"auto".equals(tune))return;
        autoIndex=SudokuEngine.nextAutoIndex(autoIndex);
        if(SudokuEngine.tuneShouldPlay(tune,foreground))startMusicLocked(true);
        scheduleAuto();
    }
    public synchronized void setForeground(boolean fg){
        foreground=fg;
        if(SudokuEngine.tuneShouldPlay(tune,foreground))startMusicLocked(false);
        else pauseMusicLocked();
    }
    /** Called on resume and on every tap: if it should be playing and isn't, fix it. */
    public synchronized void ensurePlaying(){
        if(!SudokuEngine.tuneShouldPlay(tune,foreground)||focusPaused)return;
        boolean playing=false;
        try{playing=player!=null&&player.isPlaying();}catch(Exception e){releasePlayerLocked();}
        if(!playing)startMusicLocked(false);
    }
    public synchronized boolean isMusicRunning(){
        try{return player!=null&&player.isPlaying();}catch(Exception e){return false;}
    }
    public synchronized void setMusic(boolean m){setTune(m?"auto":"off");}
    public synchronized void release(){
        handler.removeCallbacks(autoRotate);
        releasePlayerLocked();abandonFocus();
        try{if(chimePlayer!=null){chimePlayer.release();chimePlayer=null;}}catch(Exception ignored){}
        try{if(pool!=null){pool.release();pool=null;}}catch(Exception ignored){}
    }

    // ---- bundled assets, extracted once to cache for MediaPlayer/SoundPool ----
    private File assetFile(String asset){
        File out=new File(ctx.getCacheDir(),asset.replace('/','_'));
        if(out.exists()&&out.length()>0)return out;
        try(InputStream in=ctx.getAssets().open(asset);OutputStream os=new FileOutputStream(out)){
            byte[] buf=new byte[16384];int n;while((n=in.read(buf))>0)os.write(buf,0,n);
        }catch(Exception e){Log.w(TAG,"asset extract failed "+asset,e);return null;}
        return out;
    }
    static String tuneAsset(String tuneId){return "tunes/"+SudokuEngine.normalizeTune(tuneId)+".wav";}
    static String sfxAsset(String name){return "sfx/"+name+".wav";}

    private void requestFocus(){
        try{
            if(audioManager==null||focusRequest!=null)return;
            AudioAttributes attrs=new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->handler.post(()->{
                    synchronized(SoundFx.this){
                        if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){
                            focusPaused=true;pauseMusicLocked();
                        }else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
                            try{if(player!=null)player.setVolume(.25f,.25f);}catch(Exception ignored){}
                        }else if(change==AudioManager.AUDIOFOCUS_GAIN){
                            focusPaused=false;
                            try{if(player!=null)player.setVolume(.9f,.9f);}catch(Exception ignored){}
                            if(SudokuEngine.tuneShouldPlay(tune,foreground))startMusicLocked(false);
                        }
                    }
                })).build();
            int r=audioManager.requestAudioFocus(focusRequest);
            Log.i(TAG,"audio focus request result="+r);
        }catch(Exception e){Log.w(TAG,"audio focus failed",e);}
    }
    private void abandonFocus(){
        try{if(audioManager!=null&&focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);}catch(Exception ignored){}
        focusRequest=null;
    }

    private synchronized void startMusicLocked(boolean restart){
        if(ctx==null||!SudokuEngine.tuneShouldPlay(tune,foreground))return;
        String want=getCurrentTune();
        try{
            if(player!=null&&want.equals(playerTune)&&!restart){
                if(!player.isPlaying())player.start();
                return;
            }
            releasePlayerLocked();
            File f=assetFile(tuneAsset(want));
            if(f==null)throw new IOException("missing tune asset "+want);
            requestFocus();
            MediaPlayer mp=new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setDataSource(f.getAbsolutePath());
            mp.setLooping(true);
            mp.setVolume(.9f,.9f);
            mp.setOnErrorListener((p,what,extra)->{
                Log.w(TAG,"MediaPlayer error what="+what+" extra="+extra+" tune="+want);
                handler.post(()->{synchronized(SoundFx.this){
                    releasePlayerLocked();
                    if(retryCount++<2&&SudokuEngine.tuneShouldPlay(tune,foreground))
                        handler.postDelayed(()->{synchronized(SoundFx.this){startMusicLocked(true);}},500);
                    else fallbackBeep();
                }});
                return true;
            });
            mp.prepare();
            mp.start();
            player=mp;playerTune=want;retryCount=0;
            Log.i(TAG,"tune playing: "+want+" durationMs="+mp.getDuration()+" isPlaying="+mp.isPlaying());
        }catch(Exception e){
            Log.w(TAG,"tune start failed "+want,e);
            releasePlayerLocked();
            if(retryCount++<2)handler.postDelayed(()->{synchronized(SoundFx.this){startMusicLocked(true);}},500);
            else fallbackBeep();
        }
    }
    private void pauseMusicLocked(){
        try{if(player!=null&&player.isPlaying())player.pause();}catch(Exception e){releasePlayerLocked();}
    }
    private void releasePlayerLocked(){
        try{if(player!=null){player.stop();player.release();}}catch(Exception ignored){}
        player=null;playerTune=null;
    }
    /** Last-resort audible proof on STREAM_MUSIC if MediaPlayer ever fails. */
    private void fallbackBeep(){
        try{
            ToneGenerator tg=new ToneGenerator(AudioManager.STREAM_MUSIC,80);
            tg.startTone(ToneGenerator.TONE_PROP_BEEP,250);
            handler.postDelayed(()->{try{tg.release();}catch(Exception ignored){}},600);
        }catch(Exception e){Log.w(TAG,"fallback beep failed",e);}
    }
    /** Soft confirmation chime on tune selection — proves the audio path. */
    public synchronized void chime(){
        if(ctx==null)return;
        try{
            if(chimePlayer!=null){chimePlayer.release();chimePlayer=null;}
            File f=assetFile("tunes/chime.wav");
            if(f==null){fallbackBeep();return;}
            MediaPlayer mp=new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setDataSource(f.getAbsolutePath());
            mp.setVolume(1f,1f);
            mp.setOnCompletionListener(p->{try{p.release();}catch(Exception ignored){}});
            mp.setOnErrorListener((p,w,e)->{fallbackBeep();return true;});
            mp.prepare();mp.start();chimePlayer=mp;
        }catch(Exception e){Log.w(TAG,"chime failed",e);fallbackBeep();}
    }

    // ---- short game effects via SoundPool on the media stream ----
    private void loadSfx(){
        try{
            pool=new SoundPool.Builder().setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            pool.setOnLoadCompleteListener((p,id,status)->{if(status==0)sfxReady.add(id);});
            for(String name:new String[]{"place","wrong","complete","win","coin","hint","erase","tap"}){
                File f=assetFile(sfxAsset(name));
                if(f!=null)sfxIds.put(name,pool.load(f.getAbsolutePath(),1));
            }
        }catch(Exception e){Log.w(TAG,"sfx load failed",e);}
    }
    public void play(String name){
        if(!SudokuEngine.gameSoundsAudible(gameSounds))return;
        try{
            Integer id=sfxIds.get(name);
            if(pool!=null&&id!=null&&sfxReady.contains(id))pool.play(id,.9f,.9f,1,0,1f);
        }catch(Exception ignored){}
    }
}
