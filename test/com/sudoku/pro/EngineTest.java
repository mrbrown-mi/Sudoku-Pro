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
        // v1.1.2 centred play group: equal space above/below, none when full
        check(SudokuEngine.centredSpacerPx(800,660)==70,"centred tall phone spacer");
        check(SudokuEngine.centredSpacerPx(800,660)*2+660==800,"centred group fills height exactly");
        check(SudokuEngine.centredSpacerPx(640,640)==0,"centred short phone no spacer");
        check(SudokuEngine.centredSpacerPx(600,660)==0,"centred overflow no negative spacer");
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
        // ---- v1.1.0: 12x12 / 15x15 generation, uniqueness, timing ----
        for(int size:new int[]{12,15}){
            check(SudokuEngine.boxRows(size)==3&&SudokuEngine.boxCols(size)==size/3,"box dims "+size);
            for(int d=0;d<4;d++){
                long gt=System.currentTimeMillis();
                SudokuEngine.Puzzle bp=SudokuEngine.generate(size,d,20261229L+size*100+d);
                long gms=System.currentTimeMillis()-gt;
                System.out.println("gen "+size+"x"+size+" d"+d+" clues="+bp.clues
                    +"/"+SudokuEngine.targetClues(size,d)+" ms="+gms);
                check(bp.size==size&&bp.puzzle.length==size*size,"big puzzle shape "+size+" d"+d);
                check(SudokuEngine.isValidComplete(size,bp.solution),"big solution valid "+size+" d"+d);
                check(SudokuEngine.countSolutions(size,bp.puzzle,2)==1,"big unique "+size+" d"+d);
                check(bp.clues>=SudokuEngine.targetClues(size,d)
                    &&bp.clues<=SudokuEngine.targetClues(size,d)+12,
                    "big clues range "+size+" d"+d+" got "+bp.clues);
                for(int i=0;i<bp.puzzle.length;i++)
                    check(bp.puzzle[i]==0||bp.puzzle[i]==bp.solution[i],"big given matches "+size);
                check(gms<6000,"big generation bounded "+size+" d"+d+" ms="+gms);
                // encode/decode roundtrip incl. two-digit values
                check(Arrays.equals(SudokuEngine.decode(SudokuEngine.encode(bp.solution),size),bp.solution),
                    "big encode roundtrip "+size);
            }
            // pad completeness: 1..size plus rubber, no duplicates
            int[] pad=SudokuEngine.padValues(size);
            check(pad.length==size+1&&pad[size]==0,"pad rubber last "+size);
            boolean[] seen=new boolean[size+1];
            for(int i=0;i<size;i++){check(pad[i]>=1&&pad[i]<=size&&!seen[pad[i]],"pad value "+size+" "+pad[i]);seen[pad[i]]=true;}
        }
        // v1.1.4 pad: 2 rows as equal as possible, first row extra if odd,
        // every card same fixed width (empty slot, never stretch)
        check(SudokuEngine.padColumns(9)==5&&SudokuEngine.padValues(9).length==10,"9 pad 5 cols");
        check(SudokuEngine.padColumns(12)==7,"12 pad 7 cols");
        check(SudokuEngine.padColumns(15)==8,"15 pad 8 cols");
        int[][] expectRows={{9,5,5},{12,7,6},{15,8,8}};
        for(int[] e:expectRows){
            int sz=e[0];
            check(SudokuEngine.padRowCount(sz,0)==e[1],"pad row1 count "+sz);
            check(SudokuEngine.padRowCount(sz,1)==e[2],"pad row2 count "+sz);
            check(e[1]+e[2]==sz+1&&e[1]>=e[2]&&e[1]-e[2]<=1,"pad rows balanced "+sz);
            // identical card width in both rows at phone widths
            for(int pw:new int[]{702,1008,1080}){
                int cw=SudokuEngine.padCardWidthPx(sz,pw,21);
                int cols=SudokuEngine.padColumns(sz);
                check(cw>0&&cw*cols+(cols-1)*21<=pw,"pad cards fit "+sz+" pw="+pw);
                check(pw-(cw*cols+(cols-1)*21)<cols,"pad width remainder <1px/card "+sz);
            }
        }
        // contradiction on big board rejected
        int[] badBig=new int[144];badBig[0]=7;badBig[1]=7;
        check(SudokuEngine.countSolutions(12,badBig,2)==0,"12 contradiction");
        int[] badBox=new int[225];badBox[0]=3;badBox[2*15+4]=3; // same 3x5 box
        check(SudokuEngine.countSolutions(15,badBox,2)==0,"15 box contradiction");
        // ---- v1.1.0: levels 101-200 + separate mode progress ----
        check(SudokuEngine.MAX_LEVEL==200,"max level 200");
        check(SudokuEngine.levelDifficulty(101)==3&&SudokuEngine.levelDifficulty(200)==3,"101-200 expert");
        check(SudokuEngine.levelTargetClues(100)==25&&SudokuEngine.levelTargetClues(101)==24
            &&SudokuEngine.levelTargetClues(200)==23,"level clues harder after 100");
        check(SudokuEngine.levelSeed(50,true)==SudokuEngine.levelSeed(50),"relaxed seed unchanged");
        check(SudokuEngine.levelSeed(50,false)!=SudokuEngine.levelSeed(50,true),"challenge seed differs");
        for(int lv:new int[]{101,150,200}){
            for(boolean rel:new boolean[]{true,false}){
                SudokuEngine.Puzzle lp=SudokuEngine.generate(9,SudokuEngine.levelDifficulty(lv),
                    SudokuEngine.levelSeed(lv,rel),SudokuEngine.levelTargetClues(lv));
                check(SudokuEngine.countSolutions(lp.puzzle,2)==1,"level unique "+lv+" rel="+rel);
                check(lp.clues>=SudokuEngine.levelTargetClues(lv)&&lp.clues<=30,"level clues "+lv+" got "+lp.clues);
            }
            SudokuEngine.Puzzle lr=SudokuEngine.generate(9,3,SudokuEngine.levelSeed(lv,true),SudokuEngine.levelTargetClues(lv));
            SudokuEngine.Puzzle lc=SudokuEngine.generate(9,3,SudokuEngine.levelSeed(lv,false),SudokuEngine.levelTargetClues(lv));
            check(!Arrays.equals(lr.puzzle,lc.puzzle),"mode level puzzles differ "+lv);
        }
        // migration: his v1.0.0 state (100 finished, 111 stars, unlock capped 100)
        StringBuilder old=new StringBuilder();
        for(int i=0;i<100;i++)old.append(i<11?'2':'1'); // 11*2+89=111 stars
        String[] mig=SudokuEngine.migrateLevelStars(old.toString());
        check(mig[0].length()==200&&mig[1].length()==200,"migration pads to 200");
        check(mig[0].substring(0,100).equals(old.toString()),"relaxed keeps all 100 levels/stars");
        check(mig[0].substring(100).equals("0".repeat(100)),"relaxed 101-200 fresh");
        check(mig[1].equals("0".repeat(200)),"challenge starts fresh");
        int migStars=0;for(char c:mig[0].toCharArray())migStars+=c-'0';
        check(migStars==111,"migration preserves 111 stars");
        check(SudokuEngine.unlockedFor(mig[0],100,200)==101,"finishing 100 opens 101");
        check(SudokuEngine.unlockedFor(mig[1],1,200)==1,"challenge unlock starts 1");
        check(SudokuEngine.unlockedFor("",1,200)==1,"fresh unlock 1");
        check(SudokuEngine.unlockedFor("111",2,200)==4,"unlock never behind finished");
        check(SudokuEngine.unlockedFor("1".repeat(200),200,200)==200,"unlock capped 200");
        check(SudokuEngine.padStars(null,200).length()==200,"padStars null safe");
        check(SudokuEngine.padStars("3x1",5).equals("30100"),"padStars sanitizes");
        // save-string size field: old 17-field save has no size (means 9),
        // new save appends size at index 17; elapsed field unchanged.
        String saveBig="1|0|3|1|1|"+SudokuEngine.encode(new int[225])+"|"
            +SudokuEngine.encode(new int[225])+"|"+SudokuEngine.encode(new int[225])
            +"|"+"0000".repeat(225)+"|0|0|77||1|0|-1|0|15";
        check(SudokuEngine.parseSaveElapsed(saveBig)==77,"big save elapsed parses");
        check(saveBig.split("\\|",-1)[17].equals("15"),"big save size field");
        check(save.split("\\|",-1).length==17,"old save has no size field");
        // ---- v1.1.1 slide+fade transition directions ----
        check(SudokuEngine.TRANSITION_MS>=280&&SudokuEngine.TRANSITION_MS<=350,"transition duration");
        check(SudokuEngine.transitionDirection("home","mode")==1,"home->mode forward");
        check(SudokuEngine.transitionDirection("mode","game")==1,"mode->game forward");
        check(SudokuEngine.transitionDirection("home","daily")==1,"home->daily forward");
        check(SudokuEngine.transitionDirection("home","levels")==1,"home->levels forward");
        check(SudokuEngine.transitionDirection("levels","game")==1,"levels->game forward");
        check(SudokuEngine.transitionDirection("daily","game")==1,"daily->game forward");
        check(SudokuEngine.transitionDirection("more","settings")==1,"more->settings forward");
        check(SudokuEngine.transitionDirection("more","how")==1,"more->how forward");
        check(SudokuEngine.transitionDirection("mode","home")==-1,"mode->home back");
        check(SudokuEngine.transitionDirection("levels","home")==-1,"levels->home back");
        check(SudokuEngine.transitionDirection("daily","home")==-1,"daily->home back");
        check(SudokuEngine.transitionDirection("settings","more")==-1,"settings->more back");
        check(SudokuEngine.transitionDirection("settings","home")==-1,"settings->home back");
        check(SudokuEngine.transitionDirection("game","home")==-1,"game->home back");
        check(SudokuEngine.transitionDirection("game","levels")==-1,"game->levels back");
        check(SudokuEngine.transitionDirection("opening","home")==1,"opening->home forward");
        // bottom nav tab order Statistics | Home | More
        check(SudokuEngine.transitionDirection("stats","home")==1,"stats->home right");
        check(SudokuEngine.transitionDirection("home","more")==1,"home->more right");
        check(SudokuEngine.transitionDirection("stats","more")==1,"stats->more right");
        check(SudokuEngine.transitionDirection("more","home")==-1,"more->home left");
        check(SudokuEngine.transitionDirection("home","stats")==-1,"home->stats left");
        check(SudokuEngine.transitionDirection("more","stats")==-1,"more->stats left");
        // same-screen refresh: no slide
        for(String sc:new String[]{"home","mode","daily","levels","stats","more","settings","how","game"})
            check(SudokuEngine.transitionDirection(sc,sc)==0,"same screen no slide "+sc);
        check(SudokuEngine.transitionDirection(null,"home")==0,"null from safe");
        check(SudokuEngine.transitionDirection("home",null)==0,"null to safe");
        // offsets: incoming from direction side, outgoing drifts opposite, smaller
        check(SudokuEngine.transitionInOffset(1,1080)>0,"in from right");
        check(SudokuEngine.transitionInOffset(-1,1080)<0,"in from left");
        check(SudokuEngine.transitionOutOffset(1,1080)<0,"out drifts left");
        check(SudokuEngine.transitionOutOffset(-1,1080)>0,"out drifts right");
        check(Math.abs(SudokuEngine.transitionOutOffset(1,1080))
            <Math.abs(SudokuEngine.transitionInOffset(1,1080)),"out drift smaller than in slide");
        check(SudokuEngine.transitionInOffset(0,1080)==0,"crossfade no offset");

        // ---- v1.1.3: box/group geometry (12: 3 rows x 4 cols, 15: 3x5) ----
        for(int size:new int[]{9,12,15}){
            int br=SudokuEngine.boxRows(size),bc=SudokuEngine.boxCols(size);
            check(br==3&&bc==size/3&&br*bc==size,"box is "+br+"x"+bc+"="+size+" cells");
            // every cell maps to the box containing exactly its br x bc block
            for(int idx=0;idx<size*size;idx++){
                int r=idx/size,c=idx%size,box=SudokuEngine.boxIndex(size,idx);
                check(box==(r/br)*(size/bc)+(c/bc),"boxIndex "+size+" cell "+idx);
                int[] cells=SudokuEngine.boxCells(size,box);
                check(cells.length==size,"box cell count "+size);
                boolean contains=false;
                for(int cell:cells){
                    if(cell==idx)contains=true;
                    check(cell/size/br==r/br&&cell%size/bc==c/bc,"box member block "+size+" "+idx+"->"+cell);
                    check(SudokuEngine.boxIndex(size,cell)==box,"box member same box "+size);
                }
                check(contains,"box contains cell "+size+" "+idx);
            }
            // boxes partition the board: size boxes, each cell in exactly one
            int[] cover=new int[size*size];
            for(int b=0;b<size;b++)for(int cell:SudokuEngine.boxCells(size,b))cover[cell]++;
            for(int v:cover)check(v==1,"boxes partition "+size);
            // separators: rows every 3, cols every size/3, never after last
            for(int i=0;i<size;i++){
                check(SudokuEngine.boxSeparatorAfter(size,i,true)==(i+1<size&&(i+1)%3==0),
                    "row separator "+size+" after "+i);
                check(SudokuEngine.boxSeparatorAfter(size,i,false)==(i+1<size&&(i+1)%bc==0),
                    "col separator "+size+" after "+i);
            }
            check(SudokuEngine.boxGapCount(size,true)==size/3-1,"row box gaps "+size);
            check(SudokuEngine.boxGapCount(size,false)==2,"col box gaps "+size);
            // peers: row+col+box union, symmetric, no self, exact count
            for(int idx=0;idx<size*size;idx++){
                int[] peers=SudokuEngine.peersOf(size,idx);
                int r=idx/size,c=idx%size;
                java.util.Set<Integer> expect=new java.util.HashSet<>();
                for(int k=0;k<size;k++){expect.add(r*size+k);expect.add(k*size+c);}
                for(int cell:SudokuEngine.boxCells(size,SudokuEngine.boxIndex(size,idx)))expect.add(cell);
                expect.remove(idx);
                check(peers.length==expect.size(),"peer count "+size+" "+idx);
                for(int peer:peers){
                    check(peer!=idx&&expect.contains(peer),"peer valid "+size);
                    boolean back=false;
                    for(int q:SudokuEngine.peersOf(size,peer))if(q==idx)back=true;
                    check(back,"peer symmetric "+size+" "+idx+"<->"+peer);
                }
            }
            // duplicate inside a box (different row AND column) = no solution;
            // same value in different boxes/rows/cols is allowed
            int[] dupBox=new int[size*size];
            dupBox[0]=1;dupBox[(br-1)*size+(bc-1)]=1;
            check(SudokuEngine.countSolutions(size,dupBox,2)==0,"duplicate in box rejected "+size);
            int[] okApart=new int[size*size];
            okApart[0]=1;okApart[br*size+bc]=1;
            check(SudokuEngine.countSolutions(size,okApart,2)>=1,"same value apart allowed "+size);
            // generated puzzle: unique + solution valid under correct boxes
            SudokuEngine.Puzzle gp=SudokuEngine.generate(size,1,424242L+size);
            check(SudokuEngine.countSolutions(size,gp.puzzle,2)==1,"unique under correct boxes "+size);
            check(SudokuEngine.isValidComplete(size,gp.solution),"valid under correct boxes "+size);
            for(int b=0;b<size;b++){
                boolean[] seenV=new boolean[size+1];
                for(int cell:SudokuEngine.boxCells(size,b)){
                    check(!seenV[gp.solution[cell]],"solution box no dup "+size+" box "+b);
                    seenV[gp.solution[cell]]=true;
                }
            }
        }
        // explicit separator positions Mohammad asked for
        check(SudokuEngine.boxSeparatorAfter(12,2,true)&&SudokuEngine.boxSeparatorAfter(12,5,true)
            &&SudokuEngine.boxSeparatorAfter(12,8,true)&&!SudokuEngine.boxSeparatorAfter(12,3,true)
            &&!SudokuEngine.boxSeparatorAfter(12,7,true),"12 rows sep after 3/6/9 only");
        check(SudokuEngine.boxSeparatorAfter(12,3,false)&&SudokuEngine.boxSeparatorAfter(12,7,false)
            &&!SudokuEngine.boxSeparatorAfter(12,2,false),"12 cols sep after 4/8 only");
        check(SudokuEngine.boxSeparatorAfter(15,11,true)&&SudokuEngine.boxSeparatorAfter(15,4,false)
            &&SudokuEngine.boxSeparatorAfter(15,9,false),"15 rows 3/6/9/12 cols 5/10");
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
