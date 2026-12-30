package com.sudoku.pro;
import android.content.Context;import android.graphics.*;import android.view.*;
import java.util.*;

public class BoardView extends View {
    public interface Listener{void onCell(int idx);}
    public Listener listener;
    public int size=9;
    public int[] values=new int[81],solution=new int[81],notes=new int[81];
    public boolean[] given=new boolean[81];
    public void setSize(int n){
        size=n;int cells=n*n;
        if(values.length!=cells){values=new int[cells];solution=new int[cells];notes=new int[cells];given=new boolean[cells];}
        sweep=new boolean[cells];selected=-1;
    }
    int boxR(){return SudokuEngine.boxRows(size);} int boxC(){return SudokuEngine.boxCols(size);}
    float gapPx(float dens){return Math.max(1.5f,dens*(size==9?2.2f:size==12?1.6f:1.2f));}
    float boxGapPx(float dens){return dens*(size==9?7f:size==12?5f:4f);}
    // v1.1.3 fix: boxes are 3 rows tall x size/3 cols wide, so the bold
    // separators differ per axis (12x12: after rows 3/6/9, cols 4/8;
    // 15x15: after rows 3/6/9/12, cols 5/10). The old code used the
    // column span for rows too, drawing 4x4 / 5x5 groups. Cell size now
    // fits BOTH axes (more row gaps on big boards) and the board content
    // is centred in the square view.
    float cellPx(float dens){
        float gap=gapPx(dens),boxGap=boxGapPx(dens);
        float byW=(getWidth()-(size-1)*gap-SudokuEngine.boxGapCount(size,false)*boxGap)/size;
        float byH=(getHeight()-(size-1)*gap-SudokuEngine.boxGapCount(size,true)*boxGap)/size;
        return Math.min(byW,byH);
    }
    float contentPx(boolean rowAxis,float dens){
        return size*cellPx(dens)+(size-1)*gapPx(dens)
            +SudokuEngine.boxGapCount(size,rowAxis)*boxGapPx(dens);
    }
    float offsetPx(boolean rowAxis,float dens){
        float view=rowAxis?getHeight():getWidth();
        return Math.max(0,(view-contentPx(rowAxis,dens))/2f);
    }
    float posXPx(int c,float dens){
        return offsetPx(false,dens)+c*(cellPx(dens)+gapPx(dens))+(c/boxC())*boxGapPx(dens);
    }
    float posYPx(int r,float dens){
        return offsetPx(true,dens)+r*(cellPx(dens)+gapPx(dens))+(r/boxR())*boxGapPx(dens);
    }
    public int selected=-1; public boolean autoCheck=true,highlight=true,paused=false,night=false;
    public int correctCell=-1; public long correctStart=0;
    public long popStart=0,shakeStart=0,sweepStart=0; public int popCell=-1,shakeCell=-1;
    public boolean[] sweep=new boolean[81];
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float downX,downY;
    public BoardView(Context c){super(c);setLayerType(LAYER_TYPE_HARDWARE,null);}
    @Override protected void onMeasure(int w,int h){
        int size=Math.min(MeasureSpec.getSize(w),MeasureSpec.getSize(h));
        if(size==0)size=MeasureSpec.getSize(w);
        setMeasuredDimension(size,size);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}
        if(e.getAction()==MotionEvent.ACTION_UP){
            float dens=getResources().getDisplayMetrics().density;
            float cell=cellPx(dens);
            int c=-1,r=-1;
            for(int i=0;i<size;i++){float x=posXPx(i,dens),y=posYPx(i,dens);
                if(e.getX()>=x&&e.getX()<=x+cell)c=i;if(e.getY()>=y&&e.getY()<=y+cell)r=i;}
            if(r>=0&&r<size&&c>=0&&c<size&&listener!=null)listener.onCell(r*size+c);
            return true;
        }
        return true;
    }
    public void triggerPop(int idx){popCell=idx;popStart=System.currentTimeMillis();correctCell=idx;correctStart=popStart;invalidate();}
    public void triggerShake(int idx){shakeCell=idx;shakeStart=System.currentTimeMillis();invalidate();}
    public void triggerSweep(Collection<Integer> cells){Arrays.fill(sweep,false);for(int i:cells)sweep[i]=true;sweepStart=System.currentTimeMillis();invalidate();}
    @Override protected void onDraw(Canvas cv){
        float dens=getResources().getDisplayMetrics().density;
        float w=getWidth(); float cell=cellPx(dens);
        long now=System.currentTimeMillis(); boolean anim=false;
        int selR=selected>=0?selected/size:-1,selC=selected>=0?selected%size:-1,selV=selected>=0&&selected<values.length?values[selected]:0;
        p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<size*size;i++){
            int r=i/size,c=i%size;
            float x=posXPx(c,dens), y=posYPx(r,dens);
            boolean wrong=autoCheck&&!given[i]&&values[i]!=0&&solution[i]!=0&&values[i]!=solution[i];
            boolean peer=highlight&&selected>=0&&(r==selR||c==selC||SudokuEngine.boxIndex(size,i)==SudokuEngine.boxIndex(size,selected));
            boolean same=highlight&&selV!=0&&values[i]==selV;
            int tile;
            if(wrong)tile=0xFFF0445E;
            else if(i==correctCell&&now-correctStart<1400){tile=0xFF7ED321;anim=true;}
            else if(given[i])tile=same?0xFFD6F0FF:(peer?0xFFF2FAFF:0xFFFFFFFF);
            else if(values[i]!=0)tile=same?0xFFBFE9FF:0xFFFFFFFF;
            // v1.5: empty tiles stay BRIGHT blue (sampled #1393F6, peer #0B63CD from
            // the reference screenshot) even on the navy night background;
            // the night flag must never darken the tiles again.
            else tile=peer?0xFF0B63CD:0xFF1393F6;
            if(i==selected&&values[i]==0&&!wrong)tile=0xFF083B7A;
            // shadow
            p.setColor(0x33003A66); cv.drawRoundRect(new RectF(x,y+dens*2,x+cell,y+cell+dens*2),cell*.16f,cell*.16f,p);
            p.setColor(tile); cv.drawRoundRect(new RectF(x,y,x+cell,y+cell),cell*.16f,cell*.16f,p);
            if(sweep[i]){
                float t=Math.min(1,(now-sweepStart)/650f); if(t<1)anim=true;
                p.setColor(Color.argb((int)(150*(1-t)),255,235,120));
                cv.drawRoundRect(new RectF(x,y,x+cell,y+cell),cell*.16f,cell*.16f,p);
            }
            if(i==selected){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(2f,cell*.06f));p.setColor(0xFFFFD93B);
                cv.drawRoundRect(new RectF(x+1.5f,y+1.5f,x+cell-1.5f,y+cell-1.5f),cell*.16f,cell*.16f,p);p.setStyle(Paint.Style.FILL);
            }
            float cx=x+cell/2,cy=y+cell/2,dx=0,scale=1;
            if(i==shakeCell){float t=(now-shakeStart)/380f;if(t<1){dx=(float)Math.sin(t*Math.PI*6)*(1-t)*cell*.12f;anim=true;}}
            if(i==popCell){float t=(now-popStart)/320f;if(t<1){scale=1+.35f*(float)Math.sin(t*Math.PI);anim=true;}}
            if(values[i]!=0&&!paused){
                p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(cell*(values[i]>=10?.44f:.58f)*scale);
                p.setColor(wrong||(i==correctCell&&now-correctStart<1400)?Color.WHITE:0xFF1287E8);
                Paint.FontMetrics fm=p.getFontMetrics();
                cv.drawText(String.valueOf(values[i]),cx+dx,cy-(fm.ascent+fm.descent)/2,p);
            }else if(notes[i]!=0&&!paused){
                int cols=size==9?3:4,rows=(size+cols-1)/cols;
                p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(cell*.20f);p.setColor(0xFFDFF3FF);
                for(int n=1;n<=size;n++)if((notes[i]&(1<<n))!=0){
                    int nr=(n-1)/cols,nc=(n-1)%cols;
                    cv.drawText(String.valueOf(n),x+(nc+.5f)*cell/cols,y+(nr+.72f)*cell/rows,p);
                }
            }
        }
        if(paused){
            p.setColor(0xD90B3D91);cv.drawRoundRect(new RectF(0,0,w,w),cell*.3f,cell*.3f,p);
            p.setColor(Color.WHITE);p.setTextSize(cell*.8f);p.setTypeface(Typeface.DEFAULT_BOLD);
            cv.drawText("\u275A\u275A",w/2,w/2+cell*.28f,p);
        }
        if(anim)postInvalidateOnAnimation();
    }
}

class ConfettiView extends View{
    private static class Bit{float x,y,vx,vy,rot,vr,size;int color;}
    private final List<Bit> bits=new ArrayList<>();private long start;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    ConfettiView(Context c){super(c);setClickable(false);}
    void burst(){
        bits.clear();Random rnd=new Random();int[] cols={0xFFF59E0B,0xFFEC4899,0xFF22C55E,0xFF38BDF8,0xFFA78BFA,0xFFFDE68A};
        for(int i=0;i<140;i++){Bit b=new Bit();b.x=rnd.nextFloat();b.y=-rnd.nextFloat()*.35f;b.vx=(rnd.nextFloat()-.5f)*.12f;b.vy=.25f+rnd.nextFloat()*.35f;b.rot=rnd.nextFloat()*360;b.vr=(rnd.nextFloat()-.5f)*540;b.size=6+rnd.nextFloat()*10;b.color=cols[i%cols.length];bits.add(b);}
        start=System.currentTimeMillis();invalidate();
    }
    @Override protected void onDraw(Canvas cv){
        if(bits.isEmpty())return;float t=(System.currentTimeMillis()-start)/1000f;if(t>3.2f){bits.clear();return;}
        for(Bit b:bits){
            float x=(b.x+b.vx*t)*getWidth(),y=(b.y+b.vy*t+.12f*t*t)*getHeight();
            cv.save();cv.translate(x,y);cv.rotate(b.rot+b.vr*t);p.setColor(b.color);
            cv.drawRoundRect(new RectF(-b.size/2,-b.size/4,b.size/2,b.size/4),3,3,p);cv.restore();
        }
        postInvalidateOnAnimation();
    }
}
