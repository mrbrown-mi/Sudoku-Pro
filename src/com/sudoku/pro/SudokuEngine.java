package com.sudoku.pro;
import java.util.*;

public final class SudokuEngine {
    public static final int EASY=0,MEDIUM=1,HARD=2,EXPERT=3;
    public static final int[] TARGET_CLUES={40,34,29,25};
    private SudokuEngine(){}

    public static final class Puzzle {
        public final int[] puzzle,solution; public final int difficulty,clues; public final long seed;
        Puzzle(int[] p,int[] s,int d,long seed){puzzle=p;solution=s;difficulty=d;this.seed=seed;int c=0;for(int v:p)if(v!=0)c++;clues=c;}
    }

    public static Puzzle generate(int difficulty,long seed){
        difficulty=Math.max(0,Math.min(3,difficulty));
        Random rnd=new Random(seed);
        Solver solver=new Solver(new int[81]);solver.fill(rnd);int[] sol=solver.g.clone();
        int[] puz=sol.clone();
        List<Integer> order=new ArrayList<>(); for(int i=0;i<81;i++)order.add(i);
        Collections.shuffle(order,rnd);
        int target=TARGET_CLUES[difficulty], clues=81;
        // Dig symmetric pairs first for a designed look, then singles if needed.
        for(int idx:order){
            if(clues<=target)break;
            int pair=80-idx;
            if(puz[idx]==0)continue;
            int remove=(pair!=idx&&puz[pair]!=0&&clues-2>=target)?2:1;
            int a=puz[idx],b=puz[pair];
            puz[idx]=0; if(remove==2)puz[pair]=0;
            if(countSolutions(puz,2)!=1){puz[idx]=a;if(remove==2)puz[pair]=b;}
            else clues-=remove;
        }
        for(int idx:order){
            if(clues<=target)break;
            if(puz[idx]==0)continue;
            int a=puz[idx];puz[idx]=0;
            if(countSolutions(puz,2)!=1)puz[idx]=a;else clues--;
        }
        return new Puzzle(puz,sol,difficulty,seed);
    }

    // Fast bitmask solver (rows/cols/boxes masks + MRV)
    static final class Solver{
        int[] g=new int[81];int[] rm=new int[9],cm=new int[9],bm=new int[9];boolean bad=false;
        Solver(int[] input){
            for(int i=0;i<81;i++){int v=input[i];g[i]=v;if(v!=0){
                int r=i/9,c=i%9,b=r/3*3+c/3,bit=1<<v;
                if((rm[r]&bit)!=0||(cm[c]&bit)!=0||(bm[b]&bit)!=0)bad=true;
                rm[r]|=bit;cm[c]|=bit;bm[b]|=bit;
            }}
        }
        int cand(int i){int r=i/9,c=i%9;return (~(rm[r]|cm[c]|bm[r/3*3+c/3]))&0x3FE;}
        int pick(int[] outMask){
            int best=-1,bestMask=0,bestCount=10;
            for(int i=0;i<81;i++)if(g[i]==0){
                int m=cand(i),cnt=Integer.bitCount(m);
                if(cnt==0)return -2;
                if(cnt<bestCount){bestCount=cnt;best=i;bestMask=m;if(cnt==1)break;}
            }
            outMask[0]=bestMask;return best;
        }
        void set(int i,int v){int r=i/9,c=i%9,b=r/3*3+c/3,bit=1<<v;g[i]=v;rm[r]|=bit;cm[c]|=bit;bm[b]|=bit;}
        void unset(int i,int v){int r=i/9,c=i%9,b=r/3*3+c/3,bit=~(1<<v);g[i]=0;rm[r]&=bit;cm[c]&=bit;bm[b]&=bit;}
        int count(int cap){
            if(bad)return 0;
            int[] m=new int[1];int idx=pick(m);
            if(idx==-2)return 0;if(idx<0)return 1;
            int total=0;
            for(int n=1;n<=9;n++)if((m[0]&(1<<n))!=0){
                set(idx,n);total+=count(cap-total);unset(idx,n);
                if(total>=cap)return total;
            }
            return total;
        }
        boolean solve(){
            if(bad)return false;
            int[] m=new int[1];int idx=pick(m);
            if(idx==-2)return false;if(idx<0)return true;
            for(int n=1;n<=9;n++)if((m[0]&(1<<n))!=0){set(idx,n);if(solve())return true;unset(idx,n);}
            return false;
        }
        boolean fill(Random rnd){
            int[] m=new int[1];int idx=pick(m);
            if(idx==-2)return false;if(idx<0)return true;
            int cnt=Integer.bitCount(m[0]);int[] nums=new int[cnt];int k=0;
            for(int n=1;n<=9;n++)if((m[0]&(1<<n))!=0)nums[k++]=n;
            for(int i=nums.length-1;i>0;i--){int j=rnd.nextInt(i+1);int t=nums[i];nums[i]=nums[j];nums[j]=t;}
            for(int n:nums){set(idx,n);if(fill(rnd))return true;unset(idx,n);}
            return false;
        }
    }
    public static int candidates(int[] g,int idx){return new Solver(g).cand(idx);}
    public static int countSolutions(int[] input,int cap){return new Solver(input).count(cap);}
    public static int[] solve(int[] input){Solver s=new Solver(input);return s.solve()?s.g.clone():null;}
    public static boolean isValidComplete(int[] g){
        if(g==null||g.length!=81)return false;
        for(int v:g)if(v<1||v>9)return false;
        return countSolutions(g,2)==1;
    }
    public static long dailySeed(int year,int month,int day){
        return 0x51D0C0DEL ^ (year*10000L+month*100L+day)*2654435761L;
    }
    public static int dailyDifficulty(int year,int month,int day){
        int v=(year*372+month*31+day)%7;
        return v<2?EASY:(v<5?MEDIUM:(v<6?HARD:EXPERT));
    }
    public static long levelSeed(int level){return 0x1E7E15L ^ level*40503L*2654435761L;}
    public static int levelDifficulty(int level){
        if(level<=25)return EASY; if(level<=55)return MEDIUM; if(level<=85)return HARD; return EXPERT;
    }
    public static int starsFor(int mistakes,int hints,long seconds,int difficulty){
        int par=new int[]{420,720,1080,1500}[difficulty];
        int score=3;
        if(mistakes>0)score--; if(mistakes>2||hints>1)score--;
        if(seconds>par*2&&score>1)score--;
        return Math.max(1,Math.min(3,score));
    }
    public static int coinReward(int difficulty,int mistakes,int hints,boolean daily,boolean level){
        int base=new int[]{20,30,45,70}[difficulty];
        if(mistakes==0)base+=15; if(hints==0)base+=5;
        if(daily)base+=25; if(level)base+=10;
        return base;
    }
    /** returns {currentStreak,bestStreak,changed?1:0}; dates as yyyyMMdd ints, yesterday computed by caller epoch day. */
    public static int[] streakUpdate(int current,int best,long lastEpochDay,long todayEpochDay){
        if(lastEpochDay==todayEpochDay)return new int[]{Math.max(1,current),Math.max(best,current),0};
        int cur=(lastEpochDay==todayEpochDay-1)?current+1:1;
        return new int[]{cur,Math.max(best,cur),1};
    }
    public static int pointsCorrect(int difficulty){return 10+Math.max(0,Math.min(3,difficulty))*5;}
    public static int completionBonus(int difficulty,int units){return units*(25+Math.max(0,Math.min(3,difficulty))*10);}
    public static int mistakePenalty(){return 5;}
    public static int hintPenalty(){return 10;}
    public static int winBonus(int difficulty,int mistakes,int hints,long seconds){
        int par=new int[]{420,720,1080,1500}[Math.max(0,Math.min(3,difficulty))];
        int b=100+difficulty*50;
        if(mistakes==0)b+=50; if(hints==0)b+=25;
        if(seconds>0&&seconds<par)b+=(int)Math.min(100,(par-seconds)/6);
        return b;
    }
    public static int applyScore(int score,int delta){return Math.max(0,score+delta);}
    /** Badge delta: recent-window value minus earlier value; 0 when no earlier baseline. */
    public static int statDelta(int recent,int earlier,boolean hasEarlier){return hasEarlier?recent-earlier:0;}
    // ---- v1.2 display / navigation / layout helpers (unit-tested) ----
    public static final int BACK_EXIT=0,BACK_HOME=1,BACK_PAUSE_POPUP=2,BACK_SKIP_OPENING=3;
    /** Back behaviour: game shows pause popup, opening skips, inner screens go Home, Home exits. */
    public static int backAction(String screen,boolean inGame){
        if(inGame)return BACK_PAUSE_POPUP;
        if("opening".equals(screen))return BACK_SKIP_OPENING;
        if(screen==null||"home".equals(screen))return BACK_EXIT;
        return BACK_HOME;
    }
    /** Statistics counts always show a number, 0 when none yet. */
    public static String formatStatCount(int v){return String.valueOf(Math.max(0,v));}
    /** Statistics times show --:-- until a real time exists. */
    public static String formatStatTime(int seconds){
        if(seconds<=0)return "--:--";
        return String.format(java.util.Locale.US,"%02d:%02d",seconds/60,seconds%60);
    }
    /** One-hand number pad width as a fraction of screen width (~65%). */
    public static float padWidthFraction(){return 0.65f;}
    public static int padWidthPx(int screenWidthPx){return Math.round(screenWidthPx*padWidthFraction());}
    /** Board size that leaves room for header+score+info+message+pad on one screen. */
    public static int boardSizePx(int screenWidthPx,int screenHeightPx,int reservedPx,int maxPx){
        int byWidth=screenWidthPx;
        int byHeight=Math.max(0,screenHeightPx-reservedPx);
        return Math.max(0,Math.min(maxPx,Math.min(byWidth,byHeight)));
    }
    // ---- v1.3 timer state: exact elapsed survives pause/resume/Home/Continue/reopen ----
    /** One second tick: advances only while actively playing; never resets. */
    public static int timerAfterTick(int elapsed,boolean inGame,boolean paused,boolean gameOver,boolean won){
        return (inGame&&!paused&&!gameOver&&!won)?elapsed+1:Math.max(0,elapsed);
    }
    /** Pausing (popup, back, leaving app) keeps the exact elapsed time. */
    public static int timerAfterPause(int elapsed){return Math.max(0,elapsed);}
    /** Play/resume continues from the exact paused time, never from zero. */
    public static int timerAfterResume(int elapsed){return Math.max(0,elapsed);}
    /** Home -> Continue / reopen: saved elapsed wins; a stale zero never wipes a real time. */
    public static int timerAfterContinue(int savedElapsed,int backupElapsed){
        return Math.max(Math.max(0,savedElapsed),Math.max(0,backupElapsed));
    }
    /** Only an explicit Restart (or a brand-new game) resets the clock. */
    public static int timerAfterRestart(){return 0;}
    /** Elapsed field (index 11) of a save string; -1 when unreadable. */
    public static int parseSaveElapsed(String save){
        if(save==null)return -1;
        String[] parts=save.split("\\|",-1);
        if(parts.length<12)return -1;
        try{return Integer.parseInt(parts[11]);}catch(NumberFormatException e){return -1;}
    }
    // ---- v1.4 relaxing background tunes (pure state logic, unit-tested) ----
    public static final String[] TUNES={"auto","garden","calm","bounce","dusk","quest","santur","off","musicbox","rain","arcade","cafe"};
    public static final String[] AUTO_TUNES={"garden","calm","bounce","dusk","quest","santur","musicbox","rain","arcade","cafe"};
    public static String normalizeTune(String tune){
        if(tune==null)return "auto";
        String t=tune.trim().toLowerCase(java.util.Locale.US).replace(" ","").replace("_","");
        if(t.equals("musicbox"))return "musicbox";
        for(String x:TUNES)if(x.equals(t))return x;
        return "auto";
    }
    /** First-run/upgrade default: Auto, unless the old calm-music switch was explicitly turned off. */
    public static String defaultTune(boolean hasOldMusicPref,boolean oldMusicOn){
        return (hasOldMusicPref&&!oldMusicOn)?"off":"auto";
    }
    /**
     * v1.7: background tune and game sounds are fully independent controls.
     * The tune plays in the foreground whenever a tune (not Off) is chosen —
     * the game-sounds switch must never mute or stop it.
     */
    public static boolean tuneShouldPlay(String tune,boolean foreground){
        return foreground&&!"off".equals(normalizeTune(tune));
    }
    /** Short game effects (tap/correct/wrong/win...) obey only the game-sounds switch. */
    public static boolean gameSoundsAudible(boolean gameSoundsOn){
        return gameSoundsOn;
    }
    /**
     * v1.7 upgrade split of the old master "sound" switch: an existing
     * game-sounds choice wins; otherwise the old switch becomes the
     * game-sounds setting (previously muted = game sounds off, tune on).
     */
    public static boolean migrateGameSounds(boolean hasGameSoundsPref,boolean gameSoundsPref,boolean legacySoundOn){
        return hasGameSoundsPref?gameSoundsPref:legacySoundOn;
    }
    /**
     * Tune kept across the v1.7 split: his chosen tune keeps playing. Only a
     * previously-muted phone with tune Off is revived to Auto, because that
     * mute meant "game sounds off", not "no tune" (his stated intent).
     */
    public static String tuneAfterSplit(String tune,boolean legacySoundOn){
        String t=normalizeTune(tune);
        return (!legacySoundOn&&"off".equals(t))?"auto":t;
    }
    /** Tune actually heard: Auto resolves to the current rotation entry. */
    public static String resolveTune(String tune,int autoIndex){
        String t=normalizeTune(tune);
        if(!"auto".equals(t))return t;
        int i=((autoIndex%AUTO_TUNES.length)+AUTO_TUNES.length)%AUTO_TUNES.length;
        return AUTO_TUNES[i];
    }
    public static int nextAutoIndex(int autoIndex){return autoIndex+1;}
    /** Statistics win percentage for the Games Played card; 0 when nothing played. */
    public static int winPercent(int played,int won){
        if(played<=0)return 0;
        return Math.max(0,Math.min(100,Math.max(0,won)*100/played));
    }
    public static String encode(int[] a){StringBuilder s=new StringBuilder();for(int v:a)s.append((char)('0'+v));return s.toString();}
    public static int[] decode(String s){int[] a=new int[81];if(s==null)return a;for(int i=0;i<Math.min(81,s.length());i++)a[i]=s.charAt(i)-'0';return a;}
}
