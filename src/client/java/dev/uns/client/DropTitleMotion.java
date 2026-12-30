package dev.uns.client;

/** Time-based motion, independent of rendering frame rate. */
final class DropTitleMotion {
    record Frame(float alpha,float scale,float y) {}
    static Frame at(long age,long remaining,boolean enabled) {
        if(remaining<=0) return new Frame(0,1,0);
        if(!enabled) return new Frame(1,1,0);
        double t=Math.clamp(age/240d,0,1),fade=Math.clamp(remaining/250d,0,1);
        double enter=1-Math.pow(1-t,3);
        double pop=1+2.70158*Math.pow(t-1,3)+1.70158*Math.pow(t-1,2);
        double alphaIn=1-Math.pow(1-Math.clamp(age/180d,0,1),3);
        return new Frame((float)(alphaIn*fade*fade*(3-2*fade)),(float)((.88+.12*pop)*(.97+.03*fade)),(float)(12*(1-enter)-8*(1-fade)));
    }
    private DropTitleMotion() {}
}
