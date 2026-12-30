package com.sudoku.pro;
import java.util.*;

public final class SudokuEngine {
    public static final int EASY=0,MEDIUM=1,HARD=2,EXPERT=3;
    public static final int[] TARGET_CLUES={40,34,29,25};
    private SudokuEngine(){}

    public static final class Puzzle {
        public final int[] puzzle,solution; public final int difficulty,clues,size; public final long seed;
        Puzzle(int[] p,int[] s,int d,long seed){this(p,s,d,seed,9);}
        Puzzle(int[] p,int[] s,int d,long seed,int size){puzzle=p;solution=s;difficulty=d;this.seed=seed;this.size=size;int c=0;for(int v:p)if(v!=0)c++;clues=c;}
    }
    // ---- v1.1.0 board sizes: 9x9 (3x3 boxes), 12x12 (3x4), 15x15 (3x5) ----
    public static final int[] SIZES={9,12,15};
    public static int boxRows(int size){return 3;}
    public static int boxCols(int size){return size/3;}
    /** Box index of a cell: boxes are boxRows tall x boxCols wide
     *  (9:3x3, 12:3 rows x 4 cols, 15:3 rows x 5 cols), numbered
     *  left-to-right, top-to-bottom. Single source of truth for
     *  generator, solver, peers, highlight and drawing separators. */
    public static int boxIndex(int size,int idx){
        int r=idx/size,c=idx%size;
        return (r/boxRows(size))*(size/boxCols(size))+(c/boxCols(size));
    }
    /** Cells of one box, exactly size cells (12 for 12x12, 15 for 15x15). */
    public static int[] boxCells(int size,int box){
        int br=boxRows(size),bc=boxCols(size),perRow=size/bc;
        int r0=(box/perRow)*br,c0=(box%perRow)*bc;
        int[] out=new int[size];int k=0;
        for(int a=0;a<br;a++)for(int b=0;b<bc;b++)out[k++]=(r0+a)*size+c0+b;
        return out;
    }
    /** True when a bold box separator goes AFTER row/col i (0-based).
     *  12x12: rows after 2,5,8 (i.e. rows 3/6/9), cols after 3,7 (4/8).
     *  15x15: rows after 2,5,8,11, cols after 4,9. 9x9: after 2,5 both. */
    public static boolean boxSeparatorAfter(int size,int i,boolean rowAxis){
        int span=rowAxis?boxRows(size):boxCols(size);
        return i+1<size&&(i+1)%span==0;
    }
    /** Number of bold box gaps along one axis. */
    public static int boxGapCount(int size,boolean rowAxis){
        return size/(rowAxis?boxRows(size):boxCols(size))-1;
    }
    /** All peers of a cell (same row, column or box), excluding itself. */
    public static int[] peersOf(int size,int idx){
        java.util.Set<Integer> set=new java.util.TreeSet<>();
        int r=idx/size,c=idx%size;
        for(int k=0;k<size;k++){set.add(r*size+k);set.add(k*size+c);}
        for(int cell:boxCells(size,boxIndex(size,idx)))set.add(cell);
        set.remove(idx);
        int[] out=new int[set.size()];int k=0;
        for(int v:set)out[k++]=v;
        return out;
    }
    public static int cells(int size){return size*size;}
    public static boolean isSize(int size){return size==9||size==12||size==15;}
    /** Target givens per size/difficulty. Big boards keep a higher given
     *  ratio so generation stays fast and the puzzle stays human. */
    public static int targetClues(int size,int difficulty){
        int d=Math.max(0,Math.min(3,difficulty));
        if(size==12)return new int[]{74,63,54,47}[d];
        if(size==15)return new int[]{116,102,90,84}[d];
        return TARGET_CLUES[d];
    }
    public static Puzzle generate(int size,int difficulty,long seed){
        return generate(size,difficulty,seed,targetClues(size,difficulty));
    }
    public static Puzzle generate(int size,int difficulty,long seed,int target){
        if(size==9){
            if(target==TARGET_CLUES[Math.max(0,Math.min(3,difficulty))])return generate(difficulty,seed);
            return generate9(difficulty,seed,target);
        }
        difficulty=Math.max(0,Math.min(3,difficulty));
        Random rnd=new Random(seed);
        BigSolver solver=new BigSolver(new int[cells(size)],size);
        solver.fill(rnd);
        int[] sol=solver.val.clone();int[] puz=sol.clone();int cells=cells(size);
        List<Integer> order=new ArrayList<>();for(int i=0;i<cells;i++)order.add(i);
        Collections.shuffle(order,rnd);
        int clues=cells;
        // Hard generation deadline: a removal whose uniqueness proof is too
        // expensive is simply kept as a given, and digging stops at the
        // deadline. Every accepted removal was proven unique, so the
        // puzzle always has exactly one solution and never hangs the phone.
        long deadline=System.currentTimeMillis()+3000;
        for(int idx:order){
            if(clues<=target||System.currentTimeMillis()>deadline)break;
            int pair=cells-1-idx;if(puz[idx]==0)continue;
            int remove=(pair!=idx&&puz[pair]!=0&&clues-2>=target)?2:1;
            int a=puz[idx],b=puz[pair];
            puz[idx]=0;if(remove==2)puz[pair]=0;
            if(new BigSolver(puz,size).count(2,20000)!=1){puz[idx]=a;if(remove==2)puz[pair]=b;}
            else clues-=remove;
        }
        for(int idx:order){
            if(clues<=target||System.currentTimeMillis()>deadline)break;
            if(puz[idx]==0)continue;
            int a=puz[idx];puz[idx]=0;
            if(new BigSolver(puz,size).count(2,20000)!=1)puz[idx]=a;else clues--;
        }
        return new Puzzle(puz,sol,difficulty,seed,size);
    }
    static Puzzle generate9(int difficulty,long seed,int target){
        difficulty=Math.max(0,Math.min(3,difficulty));
        Random rnd=new Random(seed);
        Solver solver=new Solver(new int[81]);solver.fill(rnd);int[] sol=solver.g.clone();
        int[] puz=sol.clone();
        List<Integer> order=new ArrayList<>();for(int i=0;i<81;i++)order.add(i);
        Collections.shuffle(order,rnd);
        int clues=81;
        for(int idx:order){
            if(clues<=target)break;
            int pair=80-idx;if(puz[idx]==0)continue;
            int remove=(pair!=idx&&puz[pair]!=0&&clues-2>=target)?2:1;
            int a=puz[idx],b=puz[pair];
            puz[idx]=0;if(remove==2)puz[pair]=0;
            if(countSolutions(puz,2)!=1){puz[idx]=a;if(remove==2)puz[pair]=b;}
            else clues-=remove;
        }
        for(int idx:order){
            if(clues<=target)break;
            if(puz[idx]==0)continue;
            int a=puz[idx];puz[idx]=0;
            if(countSolutions(puz,2)!=1)puz[idx]=a;else clues--;
        }
        return new Puzzle(puz,sol,difficulty,seed,9);
    }
    /** Propagation solver for 12x12 / 15x15: candidate masks, naked +
     *  hidden single propagation, MRV branching, node budget. */
    static final class BigSolver{
        final int n,br,bc,cells,full;int[] val,cand;boolean bad=false;long nodes=0;
        static final Map<Integer,int[][]> PEERS=new HashMap<>();
        static final Map<Integer,int[][]> UNITS=new HashMap<>();
        final int[][] peers,units;
        static int[][] peersFor(int n){
            int[][] cached=PEERS.get(n);if(cached!=null)return cached;
            int br=3,bc=n/3;int[][] out=new int[n*n][];
            for(int i=0;i<n*n;i++){int r=i/n,c=i%n;Set<Integer> set=new HashSet<>();
                for(int k=0;k<n;k++){set.add(r*n+k);set.add(k*n+c);}
                int r0=r/br*br,c0=c/bc*bc;
                for(int a=0;a<br;a++)for(int b=0;b<bc;b++)set.add((r0+a)*n+c0+b);
                set.remove(i);out[i]=set.stream().mapToInt(Integer::intValue).toArray();}
            PEERS.put(n,out);return out;
        }
        static int[][] unitsFor(int n){
            int[][] cached=UNITS.get(n);if(cached!=null)return cached;
            int br=3,bc=n/3;List<int[]> list=new ArrayList<>();
            for(int r=0;r<n;r++){int[] u=new int[n];for(int c=0;c<n;c++)u[c]=r*n+c;list.add(u);}
            for(int c=0;c<n;c++){int[] u=new int[n];for(int r=0;r<n;r++)u[r]=r*n+c;list.add(u);}
            for(int brI=0;brI<n/br;brI++)for(int bcI=0;bcI<n/bc;bcI++){
                int[] u=new int[n];int k=0;
                for(int a=0;a<br;a++)for(int b=0;b<bc;b++)u[k++]=(brI*br+a)*n+bcI*bc+b;
                list.add(u);}
            int[][] out=list.toArray(new int[0][]);UNITS.put(n,out);return out;
        }
        BigSolver(int[] input,int size){
            n=size;br=3;bc=size/3;cells=n*n;int f=0;for(int v=1;v<=n;v++)f|=1<<v;full=f;
            val=new int[cells];cand=new int[cells];Arrays.fill(cand,full);
            peers=peersFor(n);units=unitsFor(n);
            for(int i=0;i<cells;i++)if(input[i]!=0){if(!assign(i,input[i]))bad=true;}
            if(!bad&&!hiddenSingles())bad=true;
        }
        BigSolver(BigSolver o){
            n=o.n;br=o.br;bc=o.bc;cells=o.cells;full=o.full;
            val=o.val.clone();cand=o.cand.clone();peers=o.peers;units=o.units;bad=o.bad;
        }
        boolean assign(int i,int v){
            if(val[i]==v)return true;if(val[i]!=0)return false;
            if((cand[i]&(1<<v))==0)return false;
            ArrayDeque<int[]> q=new ArrayDeque<>();q.add(new int[]{i,v});
            while(!q.isEmpty()){
                int[] cur=q.poll();int cell=cur[0],vv=cur[1];
                if(val[cell]==vv)continue;if(val[cell]!=0)return false;
                if((cand[cell]&(1<<vv))==0)return false;
                val[cell]=vv;cand[cell]=1<<vv;
                for(int p:peers[cell]){
                    if(val[p]==vv)return false;
                    if(val[p]==0&&(cand[p]&(1<<vv))!=0){
                        cand[p]&=~(1<<vv);
                        if(cand[p]==0)return false;
                        if(Integer.bitCount(cand[p])==1)
                            q.add(new int[]{p,Integer.numberOfTrailingZeros(cand[p])});
                    }
                }
            }
            return true;
        }
        boolean hiddenSingles(){
            boolean changed=true;
            while(changed){
                changed=false;
                for(int[] unit:units){
                    for(int v=1;v<=n;v++){
                        int found=-1,count=0;boolean placed=false;
                        for(int cell:unit){
                            if(val[cell]==v){placed=true;break;}
                            if(val[cell]==0&&(cand[cell]&(1<<v))!=0){found=cell;count++;if(count>1)break;}
                        }
                        if(placed)continue;
                        if(count==0)return false;
                        if(count==1){if(!assign(found,v))return false;changed=true;}
                    }
                }
            }
            return true;
        }
        /** Solutions up to cap; -1 when the node budget runs out (unknown). */
        int count(int cap,long budget){
            if(bad)return 0;
            if(++nodes>budget)return -1;
            int best=-1,bestCnt=n+1,bestMask=0;
            for(int i=0;i<cells;i++)if(val[i]==0){
                int cnt=Integer.bitCount(cand[i]);
                if(cnt==0)return 0;
                if(cnt<bestCnt){bestCnt=cnt;best=i;bestMask=cand[i];if(cnt==2)break;}
            }
            if(best<0)return 1;
            int total=0;
            for(int v=1;v<=n;v++)if((bestMask&(1<<v))!=0){
                BigSolver copy=new BigSolver(this);copy.nodes=nodes;
                if(copy.assign(best,v)&&copy.hiddenSingles()){
                    int sub=copy.count(cap-total,budget);nodes=copy.nodes;
                    if(sub<0)return -1;
                    total+=sub;
                }else nodes=copy.nodes;
                if(total>=cap)return total;
            }
            return total;
        }
        boolean fill(Random rnd){
            int best=-1,bestCnt=n+1,bestMask=0;
            for(int i=0;i<cells;i++)if(val[i]==0){
                int cnt=Integer.bitCount(cand[i]);
                if(cnt==0)return false;
                if(cnt<bestCnt){bestCnt=cnt;best=i;bestMask=cand[i];}
            }
            if(best<0)return true;
            int[] nums=new int[bestCnt];int k=0;
            for(int v=1;v<=n;v++)if((bestMask&(1<<v))!=0)nums[k++]=v;
            for(int i=nums.length-1;i>0;i--){int j=rnd.nextInt(i+1);int t=nums[i];nums[i]=nums[j];nums[j]=t;}
            for(int v:nums){
                BigSolver copy=new BigSolver(this);
                if(copy.assign(best,v)&&copy.hiddenSingles()&&copy.fill(rnd)){
                    val=copy.val;cand=copy.cand;return true;
                }
            }
            return false;
        }
    }
    public static int countSolutions(int size,int[] input,int cap){
        if(size==9)return countSolutions(input,cap);
        return new BigSolver(input,size).count(cap,Long.MAX_VALUE/4);
    }
    public static boolean isValidComplete(int size,int[] g){
        if(g==null||g.length!=cells(size))return false;
        for(int v:g)if(v<1||v>size)return false;
        for(int[] unit:BigSolver.unitsFor(size)){
            int mask=0;for(int cell:unit)mask|=1<<g[cell];
            int full=0;for(int v=1;v<=size;v++)full|=1<<v;
            if(mask!=full)return false;
        }
        return true;
    }
    /** Number-pad layout: values in order, 0 = rubber. Cards (numbers +
     *  rubber) split into 2 rows as equal as possible; first row gets the
     *  extra card when odd, so second row has fewer (9:5+5, 12:7+6,
     *  15:8+8). Every card is the same fixed width — an empty slot fills
     *  the short row instead of stretching its cards. */
    public static int padColumns(int size){return (size+2)/2;}
    public static int padRowCount(int size,int row){
        int total=size+1,cols=padColumns(size);
        return row==0?Math.min(cols,total):Math.max(0,total-cols);
    }
    /** Fixed card width px for a pad of padWidthPx with gapPx between cards. */
    public static int padCardWidthPx(int size,int padWidthPx,int gapPx){
        int cols=padColumns(size);
        return (padWidthPx-(cols-1)*gapPx)/cols;
    }
    public static int[] padValues(int size){
        int[] out=new int[size+1];
        for(int i=0;i<size;i++)out[i]=i+1;
        out[size]=0;return out;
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
    public static final int MAX_LEVEL=200;
    public static long levelSeed(int level){return levelSeed(level,true);}
    /** Relaxed keeps the original level seeds (same puzzles as v1.0.0);
     *  Challenge levels are different puzzles. */
    public static long levelSeed(int level,boolean relaxed){
        long base=0x1E7E15L ^ level*40503L*2654435761L;
        return relaxed?base:base^0xC4A11E6EL;
    }
    public static int levelDifficulty(int level){
        if(level<=25)return EASY; if(level<=55)return MEDIUM; if(level<=85)return HARD; return EXPERT;
    }
    /** Levels 101-200 are Expert with fewer givens than 86-100. */
    public static int levelTargetClues(int level){
        if(level>150)return 23;
        if(level>100)return 24;
        return TARGET_CLUES[levelDifficulty(level)];
    }
    /** Effective unlock: stored value, but never behind finished levels.
     *  Finishing level 100 in v1.0.0 (stored unlock capped at 100)
     *  therefore opens 101 after the upgrade. */
    public static int unlockedFor(String stars,int stored,int total){
        int consecutive=0;
        if(stars!=null)while(consecutive<stars.length()&&stars.charAt(consecutive)>'0')consecutive++;
        return Math.max(1,Math.min(total,Math.max(stored,consecutive+1)));
    }
    /** Pad a stars string to total levels, preserving every earned star. */
    public static String padStars(String stars,int total){
        char[] arr=new char[total];Arrays.fill(arr,'0');
        if(stars!=null)for(int i=0;i<Math.min(total,stars.length());i++){
            char c=stars.charAt(i);arr[i]=(c>='0'&&c<='3')?c:'0';
        }
        return new String(arr);
    }
    /** v1.0.0 -> v1.1.0 level migration: existing shared progress becomes
     *  Relaxed (its puzzles keep the original seeds); Challenge starts
     *  fresh with its own different levels. Nothing is lost.
     *  Returns {relaxedStars, challengeStars}. */
    public static String[] migrateLevelStars(String oldStars){
        return new String[]{padStars(oldStars,MAX_LEVEL),padStars("",MAX_LEVEL)};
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
    /** v1.1.2: play group (header+board+pad) vertically centred — equal
     *  flexible space above and below; zero when the group fills the screen. */
    public static int centredSpacerPx(int screenHeightPx,int groupHeightPx){
        return Math.max(0,(screenHeightPx-groupHeightPx)/2);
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
    // ---- v1.1.1 smooth slide+fade screen transitions (pure logic) ----
    public static final int TRANSITION_MS=320;
    static int screenDepth(String s){
        if(s==null||"opening".equals(s))return 0;
        if("home".equals(s)||"stats".equals(s)||"more".equals(s))return 1;
        if("game".equals(s))return 3;
        return 2; // mode, daily, levels, settings, how
    }
    static int tabOrder(String s){
        if("stats".equals(s))return 0;
        if("home".equals(s))return 1;
        if("more".equals(s))return 2;
        return -1;
    }
    /** +1 forward (new slides in from right), -1 back (from left),
     *  0 same screen / crossfade only. Bottom-nav tabs slide by tab
     *  order (Statistics | Home | More); deeper screens go forward,
     *  returning to a shallower screen reverses. */
    public static int transitionDirection(String from,String to){
        if(from==null||to==null||from.equals(to))return 0;
        int tf=tabOrder(from),tt=tabOrder(to);
        if(tf>=0&&tt>=0)return tt>tf?1:-1;
        int d=screenDepth(to)-screenDepth(from);
        if(d!=0)return d>0?1:-1;
        return 1; // equal-depth sibling (e.g. Daily -> Levels): forward
    }
    /** Incoming screen starts this far off-centre (px) and slides to 0. */
    public static float transitionInOffset(int dir,int widthPx){return dir*widthPx*0.30f;}
    /** Outgoing screen drifts this far the opposite way while fading. */
    public static float transitionOutOffset(int dir,int widthPx){return -dir*widthPx*0.18f;}
    public static String encode(int[] a){StringBuilder s=new StringBuilder();for(int v:a)s.append((char)('0'+v));return s.toString();}
    public static int[] decode(String s){return decode(s,9);}
    public static int[] decode(String s,int size){
        int[] a=new int[cells(size)];if(s==null)return a;
        for(int i=0;i<Math.min(a.length,s.length());i++)a[i]=s.charAt(i)-'0';
        return a;
    }
}
