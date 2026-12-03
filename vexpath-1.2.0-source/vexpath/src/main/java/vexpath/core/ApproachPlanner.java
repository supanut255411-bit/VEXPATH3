package vexpath.core;

/**
 * Per-bot approach lane. Replaces VexBot's ChaseSpread, which builds ONE plan per target from every chaser and
 * ranks bots against each other each tick (so each bot's offset depended on all the others).
 * Here each bot owns a lane derived from its own personality, drifting slowly, nudged away from LOCAL crowding only.
 */
public final class ApproachPlanner {
    private ApproachPlanner() {}

    public static final double FULL_AT = 17.0;
    public static final double NONE_AT = 7.0;

    private static final double[] SEP = new double[3]; // main-thread scratch (all VexPath hooks run on the server thread)

    /**
     * @param out out[0], out[1] = goal offset (x,z) in world axes
     * @return false when no offset applies (target close, or lane ~ centre)
     */
    public static boolean offset(BotBrain b, double bx, double bz, double tx, double tz, double dist, long now,
                                 SpatialGrid grid, double spreadRadius, double[] out) {
        double taper = (dist - NONE_AT) / (FULL_AT - NONE_AT);
        if (taper <= 0.0) return false;
        if (taper > 1.0) taper = 1.0;

        if (now >= b.laneRetargetAt) {
            float wander = (b.rand() * 2f - 1f) * 0.35f;
            float lane = b.p.approachLane * 0.8f + wander;
            if (grid != null) {
                grid.separation(bx, bz, 4.0, b.slot, SEP);
                if (SEP[2] >= 2) {                       // crowded here: shift lane away from the crowd's side
                    double ax = tx - bx, az = tz - bz, len = Math.sqrt(ax * ax + az * az);
                    if (len > 1e-6) {
                        double lx = -az / len, lz = ax / len;       // lateral axis (left of travel)
                        double side = SEP[0] * lx + SEP[1] * lz;
                        if (Math.abs(side) > 1e-6) lane = (float) Math.max(-1.0, Math.min(1.0, lane + Math.signum(side) * 0.45));
                    }
                }
            }
            b.lane = Math.max(-1f, Math.min(1f, lane));
            // active repositioners re-plan sooner; calm bots hold a lane longer
            int hold = (int) (40 + (1f - b.p.repositionFreq) * 100 + b.rand() * 60);
            b.laneRetargetAt = now + hold;
        }

        double lateral = b.lane * spreadRadius * (0.5 + 0.5 * b.p.spacing) * taper;
        if (Math.abs(lateral) < 0.4) return false;

        double ax = tx - bx, az = tz - bz, len = Math.sqrt(ax * ax + az * az);
        if (len < 1e-6) return false;
        out[0] = -az / len * lateral;
        out[1] = ax / len * lateral;
        return true;
    }
}
