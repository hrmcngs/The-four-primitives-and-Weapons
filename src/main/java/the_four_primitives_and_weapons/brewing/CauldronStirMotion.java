package the_four_primitives_and_weapons.brewing;

/** Immutable animation session: repeated input extends the run without changing its phase. */
public record CauldronStirMotion(long startTick,long stopTick,float baseAngle) {
    public static final CauldronStirMotion IDLE=new CauldronStirMotion(-1,-1,0);
    public CauldronStirMotion {
        if(startTick < -1 || stopTick < startTick || (startTick==-1 && stopTick!=-1)
                || !Float.isFinite(baseAngle) || baseAngle<0 || baseAngle>=360)
            throw new IllegalArgumentException("Invalid stirring animation");
    }
    public float angle(long tick,float partial) {
        if(startTick<0) return baseAngle;
        double elapsed=Math.max(0,Math.min(stopTick-startTick,(tick-startTick)+(double)partial));
        return (float)((baseAngle+(elapsed%30)*12)%360);
    }
    public CauldronStirMotion stir(long now) {
        if(startTick>=0 && now>=startTick && now<stopTick) return new CauldronStirMotion(startTick,now+80,baseAngle);
        return new CauldronStirMotion(now,now+80,angle(now,0));
    }
}
