import the_four_primitives_and_weapons.brewing.CauldronStirMotion;

public final class CauldronStirMotionTest {
    private static void close(float a,float b,String message) {
        double delta=Math.abs(a-b)%360;
        if(Math.min(delta,360-delta)>.002) throw new AssertionError(message+": "+a+" vs "+b);
    }
    public static void main(String[] args) {
        for(long now:new long[]{0,7,23999,24000,1000000000L}) {
            var idle=CauldronStirMotion.IDLE;
            var motion=idle.stir(now);
            close(motion.angle(now,0),idle.angle(now,0),"Starting must not teleport");
            close(motion.angle(now+6,0),72,"Rotation advances from the starting pose");
            var extended=motion.stir(now+6);
            for(float partial:new float[]{0,.25f,.9f}) close(extended.angle(now+6,partial),motion.angle(now+6,partial),"Repeated input must preserve the current phase");
            close(extended.angle(now+86,0),extended.angle(now+1000,.9f),"Stopped pose must remain fixed");
            var restarted=extended.stir(now+1000);
            close(restarted.angle(now+1000,0),extended.angle(now+1000,0),"Restarting must continue from the stopped pose");
            var restored=new CauldronStirMotion(extended.startTick(),extended.stopTick(),extended.baseAngle());
            close(restored.angle(now+45,.5f),extended.angle(now+45,.5f),"A restored session must keep its phase");
        }
        var motion=CauldronStirMotion.IDLE.stir(23999);
        close(motion.angle(23999,.99999f),motion.angle(24000,0),"Crossing a world-day boundary must be continuous");
        boolean rejected=false;
        try { new CauldronStirMotion(5,2,0); } catch(IllegalArgumentException expected) { rejected=true; }
        if(!rejected) throw new AssertionError("Invalid network/session data must be rejected");
        System.out.println("PASS stirring continuity across start, repeated clicks, stop, restart, day boundary and save restoration");
    }
}
