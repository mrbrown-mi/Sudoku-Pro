package com.sudoku.pro;
import java.util.*;
public class EngineTest{
    static int passed=0;
    static void check(boolean c,String m){if(!c)throw new AssertionError(m);passed++;}
    public static void main(String[] a){
        long t0=System.currentTimeMillis();
        for(int d=0;d<4;d++){
            for(int s=0;s<3;s++){
                SudokuEngine.Puzzle p=SudokuEngine.generate(d,12345L+d*1000+s);
                check(SudokuEngine.isValidComplete(p.solution),"solution valid d"+d);
                check(SudokuEngine.countSolutions(p.puzzle,2)==1,"unique d"+d+" s"+s);
                check(Arrays.equals(SudokuEngine.solve(p.puzzle),p.solution),"solve matches");
                check(p.clues>=SudokuEngine.TARGET_CLUES[d]&&p.clues<=SudokuEngine.TARGET_CLUES[d]+8,"clues range d"+d+" got "+p.clues);
                for(int i=0;i<81;i++)check(p.puzzle[i]==0||p.puzzle[i]==p.solution[i],"given matches solution");
            }
        }
        // determinism daily/level
        SudokuEngine.Puzzle d1=SudokuEngine.generate(SudokuEngine.dailyDifficulty(2026,12,18),SudokuEngine.dailySeed(2026,12,18));
        SudokuEngine.Puzzle d2=SudokuEngine.generate(SudokuEngine.dailyDifficulty(2026,12,18),SudokuEngine.dailySeed(2026,12,18));
        check(Arrays.equals(d1.puzzle,d2.puzzle),"daily deterministic");
        check(SudokuEngine.dailySeed(2026,12,18)!=SudokuEngine.dailySeed(2026,12,19),"daily seed changes");
        for(int lv:new int[]{1,25,26,55,56,85,86,100}){
            SudokuEngine.Puzzle p=SudokuEngine.generate(SudokuEngine.levelDifficulty(lv),SudokuEngine.levelSeed(lv));
            check(SudokuEngine.countSolutions(p.puzzle,2)==1,"level unique "+lv);
        }
        check(SudokuEngine.levelDifficulty(1)==0&&SudokuEngine.levelDifficulty(100)==3,"level difficulty bands");
        // solver rejects contradiction
        int[] bad=new int[81];bad[0]=5;bad[1]=5;check(SudokuEngine.countSolutions(bad,2)==0,"contradiction");
        check(SudokuEngine.solve(bad)==null,"unsolvable null");
        // candidates
        int[] g=new int[81];g[0]=1;g[10]=2;check((SudokuEngine.candidates(g,1)&(1<<1))==0,"candidate excludes row");
        check((SudokuEngine.candidates(g,40)&(1<<9))!=0,"candidate includes 9");
        // encode roundtrip
        check(Arrays.equals(SudokuEngine.decode(SudokuEngine.encode(d1.puzzle)),d1.puzzle),"encode roundtrip");
        // stars/coins
        check(SudokuEngine.starsFor(0,0,100,0)==3,"3 stars clean");
        check(SudokuEngine.starsFor(3,2,5000,0)==1,"1 star messy");
        check(SudokuEngine.coinReward(3,0,0,true,false)>SudokuEngine.coinReward(0,2,1,false,false),"coin reward ordering");
        // streak logic
        check(SudokuEngine.streakUpdate(5,9,100,100)[0]==5,"same day streak unchanged");
        check(SudokuEngine.streakUpdate(5,9,100,101)[0]==6,"next day streak+1");
        check(SudokuEngine.streakUpdate(5,9,100,103)[0]==1,"gap resets streak");
        check(SudokuEngine.streakUpdate(9,9,100,101)[1]==10,"best streak updates");
        check(SudokuEngine.pointsCorrect(3)>SudokuEngine.pointsCorrect(0),"score difficulty ordering");
        check(SudokuEngine.completionBonus(1,2)==70,"completion bonus");
        check(SudokuEngine.applyScore(3,-5)==0,"score floor");
        check(SudokuEngine.winBonus(0,0,0,100)>SudokuEngine.winBonus(0,2,1,100),"win bonus clean");
        check(SudokuEngine.statDelta(227,202,true)==25,"stat delta");
        check(SudokuEngine.statDelta(227,0,false)==0,"stat delta no baseline");
        // v1.2 navigation
        check(SudokuEngine.backAction("game",true)==SudokuEngine.BACK_PAUSE_POPUP,"back in game = pause popup");
        check(SudokuEngine.backAction("stats",false)==SudokuEngine.BACK_HOME,"back from stats = home");
        check(SudokuEngine.backAction("daily",false)==SudokuEngine.BACK_HOME,"back from daily = home");
        check(SudokuEngine.backAction("levels",false)==SudokuEngine.BACK_HOME,"back from levels = home");
        check(SudokuEngine.backAction("settings",false)==SudokuEngine.BACK_HOME,"back from settings = home");
        check(SudokuEngine.backAction("how",false)==SudokuEngine.BACK_HOME,"back from how = home");
        check(SudokuEngine.backAction("mode",false)==SudokuEngine.BACK_HOME,"back from mode = home");
        check(SudokuEngine.backAction("home",false)==SudokuEngine.BACK_EXIT,"back from home = exit");
        check(SudokuEngine.backAction("opening",false)==SudokuEngine.BACK_SKIP_OPENING,"back opening skips");
        // v1.2 statistics formatting: never blank
        check(SudokuEngine.formatStatCount(0).equals("0"),"stat count zero shows 0");
        check(SudokuEngine.formatStatCount(227).equals("227"),"stat count value");
        check(SudokuEngine.formatStatCount(-3).equals("0"),"stat count negative clamped");
        check(SudokuEngine.formatStatTime(0).equals("--:--"),"stat time none shows --:--");
        check(SudokuEngine.formatStatTime(285).equals("04:45"),"stat time formats");
        check(SudokuEngine.formatStatTime(25).equals("00:25"),"stat time short formats");
        // v1.2 one-hand pad + fit-one-screen board sizing
        check(SudokuEngine.padWidthFraction()>=0.62f&&SudokuEngine.padWidthFraction()<=0.68f,"pad fraction one-hand");
        check(SudokuEngine.padWidthPx(1080)==702,"pad width px");
        check(SudokuEngine.boardSizePx(1000,2200,900,1200)==1000,"board width-limited tall phone");
        check(SudokuEngine.boardSizePx(1000,1500,900,1200)==600,"board height-limited short phone fits");
        check(SudokuEngine.boardSizePx(1000,2200,900,800)==800,"board max cap");
        // v1.3 timer transitions: pause/resume/Home/Continue keep exact time
        check(SudokuEngine.timerAfterTick(65,true,false,false,false)==66,"timer ticks while playing");
        check(SudokuEngine.timerAfterTick(65,true,true,false,false)==65,"timer frozen while paused");
        check(SudokuEngine.timerAfterTick(65,false,false,false,false)==65,"timer frozen at home");
        check(SudokuEngine.timerAfterTick(65,true,false,true,false)==65,"timer frozen game over");
        check(SudokuEngine.timerAfterTick(65,true,false,false,true)==65,"timer frozen won");
        check(SudokuEngine.timerAfterPause(125)==125,"pause keeps exact 02:05");
        check(SudokuEngine.timerAfterResume(125)==125,"play resumes 02:05 not zero");
        check(SudokuEngine.timerAfterResume(SudokuEngine.timerAfterPause(3723))==3723,"pause->play roundtrip exact");
        check(SudokuEngine.timerAfterContinue(125,125)==125,"home->continue exact");
        check(SudokuEngine.timerAfterContinue(0,125)==125,"stale zero save cannot wipe time");
        check(SudokuEngine.timerAfterContinue(125,0)==125,"saved time wins over empty backup");
        check(SudokuEngine.timerAfterContinue(0,0)==0,"new game continue is zero");
        check(SudokuEngine.timerAfterRestart()==0,"restart resets timer");
        // full journey: play 65s, pause, wait, play, home, continue, reopen
        int el=0;for(int i=0;i<65;i++)el=SudokuEngine.timerAfterTick(el,true,false,false,false);
        el=SudokuEngine.timerAfterPause(el);
        for(int i=0;i<30;i++)el=SudokuEngine.timerAfterTick(el,true,true,false,false);
        check(el==65,"paused half minute adds nothing");
        el=SudokuEngine.timerAfterResume(el);
        for(int i=0;i<5;i++)el=SudokuEngine.timerAfterTick(el,true,false,false,false);
        check(el==70,"resumed clock continues from 65");
        check(SudokuEngine.timerAfterContinue(el,el)==70,"home and reopen keep 70");
        // save-string elapsed roundtrip (field 11)
        String save="1|0|1|1|1|"+SudokuEngine.encode(d1.puzzle)+"|"+SudokuEngine.encode(d1.solution)+"|"+SudokuEngine.encode(d1.puzzle)+"|"+"000".repeat(81)+"|0|0|125||1|0|-1|0";
        check(SudokuEngine.parseSaveElapsed(save)==125,"save elapsed parses 125");
        check(SudokuEngine.parseSaveElapsed("")==-1,"empty save elapsed unreadable");
        check(SudokuEngine.parseSaveElapsed(null)==-1,"null save elapsed unreadable");
        // v1.4 tune state: selection / auto / off / mute / lifecycle
        check(SudokuEngine.normalizeTune("Music box").equals("musicbox"),"tune music box normalizes");
        check(SudokuEngine.normalizeTune("CAFÉ").equals("auto")||SudokuEngine.normalizeTune("cafe").equals("cafe"),"tune cafe normalizes");
        check(SudokuEngine.normalizeTune("nonsense").equals("auto"),"unknown tune falls back to auto");
        check(SudokuEngine.normalizeTune(null).equals("auto"),"null tune is auto");
        check(SudokuEngine.defaultTune(false,false).equals("auto"),"fresh install defaults to Auto tune");
        check(SudokuEngine.defaultTune(true,true).equals("auto"),"old music on upgrades to Auto");
        check(SudokuEngine.defaultTune(true,false).equals("off"),"explicit old music off stays Off");
        check(SudokuEngine.tuneShouldPlay("rain",true),"rain plays in foreground");
        check(!SudokuEngine.tuneShouldPlay("off",true),"Off tune never plays");
        check(!SudokuEngine.tuneShouldPlay("rain",false),"backgrounding stops tune");
        // v1.7 independence: game sounds off must never stop the tune, and
        // tune Off must never change game sounds. Full toggle matrix:
        for(boolean gs:new boolean[]{true,false}){
            for(String tn:new String[]{"auto","rain","cafe","off"}){
                boolean tunePlays=SudokuEngine.tuneShouldPlay(tn,true);
                check(tunePlays==!"off".equals(tn),
                    "tune "+tn+" plays iff not Off, gameSounds="+gs);
                check(SudokuEngine.gameSoundsAudible(gs)==gs,
                    "sfx audible iff game sounds on, tune="+tn);
            }
            check(!SudokuEngine.tuneShouldPlay("rain",false),
                "backgrounded tune pauses regardless of gameSounds="+gs);
        }
        check(SudokuEngine.tuneShouldPlay("rain",true)&&!SudokuEngine.gameSoundsAudible(false),
            "game sounds OFF, tune keeps playing");
        // v1.7 migration from the old master sound switch
        check(SudokuEngine.migrateGameSounds(false,true,true),"upgrade unmuted -> game sounds on");
        check(!SudokuEngine.migrateGameSounds(false,true,false),"upgrade previously muted -> game sounds off");
        check(SudokuEngine.migrateGameSounds(true,true,false),"existing game-sounds choice wins over legacy mute");
        check(!SudokuEngine.migrateGameSounds(true,false,true),"existing game-sounds off wins over legacy on");
        check(SudokuEngine.tuneAfterSplit("rain",true).equals("rain"),"chosen tune kept on upgrade");
        check(SudokuEngine.tuneAfterSplit("rain",false).equals("rain"),"chosen tune kept even if previously muted");
        check(SudokuEngine.tuneAfterSplit("off",true).equals("off"),"deliberate tune Off respected when unmuted");
        check(SudokuEngine.tuneAfterSplit("off",false).equals("auto"),"previously muted + Off revives tune to Auto");
        check(SudokuEngine.tuneAfterSplit(null,true).equals("auto"),"missing tune defaults Auto after split");
        check(SudokuEngine.resolveTune("auto",0).equals("garden"),"auto starts at Garden");
        check(SudokuEngine.resolveTune("auto",1).equals("calm"),"auto rotates to Calm");
        check(SudokuEngine.resolveTune("santur",7).equals("santur"),"manual tune ignores auto index");
        check(SudokuEngine.resolveTune("auto",SudokuEngine.AUTO_TUNES.length).equals("garden"),"auto rotation wraps");
        check(SudokuEngine.resolveTune("auto",-1).equals("cafe"),"auto negative index wraps safely");
        check(SudokuEngine.nextAutoIndex(3)==4,"auto index advances");
        for(String tune:SudokuEngine.TUNES)check(SudokuEngine.normalizeTune(tune).equals(tune),"tune id stable "+tune);
        // v1.4 Games Played win percentage
        check(SudokuEngine.winPercent(0,0)==0,"win percent none played");
        check(SudokuEngine.winPercent(32,13)==40,"win percent 13/32 = 40");
        check(SudokuEngine.winPercent(4,4)==100,"win percent all won");
        check(SudokuEngine.winPercent(4,9)==100,"win percent clamped");
        // v1.6 bundled tune WAVs: every asset exists, decodes as 16-bit PCM,
        // and is clearly audible (RMS ~0.10), never near-silent or clipping
        for(String tune:SudokuEngine.AUTO_TUNES){
            check(SoundFx.tuneAsset(tune).equals("tunes/"+tune+".wav"),"tune asset path "+tune);
            double[] st=wavStats("assets/"+SoundFx.tuneAsset(tune));
            System.out.println("tune "+tune+" dur="+String.format("%.1f",st[2])+"s rms="+String.format("%.4f",st[0])+" peak="+String.format("%.3f",st[1]));
            check(st[2]>8,"tune "+tune+" loop longer than 8s, got "+st[2]);
            check(st[0]>0.05,"tune "+tune+" RMS audible >0.05, got "+st[0]);
            check(st[1]>0.2&&st[1]<0.95,"tune "+tune+" peak sane, got "+st[1]);
        }
        double[] ch=wavStats("assets/tunes/chime.wav");
        check(ch[0]>0.05&&ch[2]>0.2,"confirmation chime audible");
        for(String fx:new String[]{"place","wrong","complete","win","coin","hint","erase","tap"}){
            double[] st=wavStats("assets/"+SoundFx.sfxAsset(fx));
            check(st[0]>0.05,"sfx "+fx+" audible");
        }
        System.out.println("ALL "+passed+" TESTS PASSED in "+(System.currentTimeMillis()-t0)+"ms");
    }

    static double[] wavStats(String path){
        try{
            byte[] b=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path));
            int dataOff=-1,dataLen=0;
            for(int i=12;i+8<=b.length;i++){
                if(b[i]=='d'&&b[i+1]=='a'&&b[i+2]=='t'&&b[i+3]=='a'){
                    dataLen=(b[i+4]&255)|((b[i+5]&255)<<8)|((b[i+6]&255)<<16)|((b[i+7]&255)<<24);
                    dataOff=i+8;break;
                }
            }
            if(dataOff<0)throw new RuntimeException("no data chunk "+path);
            int n=Math.min(dataLen,b.length-dataOff)/2;double sum=0,peak=0;
            for(int i=0;i<n;i++){
                int v=(short)((b[dataOff+2*i]&255)|(b[dataOff+2*i+1]<<8));
                double d=v/32768.0;sum+=d*d;peak=Math.max(peak,Math.abs(d));
            }
            return new double[]{Math.sqrt(sum/Math.max(1,n)),peak,n/22050.0};
        }catch(Exception e){throw new RuntimeException(e);}
    }
}
