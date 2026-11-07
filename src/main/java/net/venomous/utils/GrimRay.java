package net.venomous.utils;

// local replica of the geometry grim's scaffolding checks use, so a "flagged" can be answered on
// the client instead of guessed at from angles.
// slab method transcribed from grim's ReachUtils.calculateIntercept (1.8 branch); the candidate
// set matches RotationPlace: current rotation, previous yaw + current pitch, fully previous
// rotation - any one hitting is a pass
public final class GrimRay {
    private GrimRay() {
    }

    // grim's eye positions for a living player: standing and sneaking
    public static final double[] EYE_HEIGHTS = {1.62D, 1.27D};

    // does a ray from the eye at (yaw, pitch) meet the box. direction convention copied from grim:
    // (-sin(yaw)cos(pitch), -sin(pitch), cos(yaw)cos(pitch)), matching getLookVector
    public static boolean hits(double eyeX, double eyeY, double eyeZ, double yaw, double pitch,
                               double minX, double minY, double minZ,
                               double maxX, double maxY, double maxZ) {
        return hits(eyeX, eyeY, eyeZ, yaw, pitch, minX, minY, minZ, maxX, maxY, maxZ,
            Double.POSITIVE_INFINITY);
    }

    // same, bounded to a max distance along the ray
    public static boolean hits(double eyeX, double eyeY, double eyeZ, double yaw, double pitch,
                               double minX, double minY, double minZ,
                               double maxX, double maxY, double maxZ, double maxDistance) {
        double ry = Math.toRadians(yaw);
        double rp = Math.toRadians(pitch);

        double dx = -Math.sin(ry) * Math.cos(rp);
        double dy = -Math.sin(rp);
        double dz = Math.cos(ry) * Math.cos(rp);

        double tMin = Double.NEGATIVE_INFINITY;
        double tMax = Double.POSITIVE_INFINITY;

        // grim's axis-parallel guard: squared direction below this counts as parallel
        double parallel = 1.0000000116860974E-7;

        if (dx * dx < parallel) {
            if (eyeX < minX || eyeX > maxX) return false;
        } else {
            double t1 = (minX - eyeX) / dx;
            double t2 = (maxX - eyeX) / dx;
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }

        if (dy * dy < parallel) {
            if (eyeY < minY || eyeY > maxY) return false;
        } else {
            double t1 = (minY - eyeY) / dy;
            double t2 = (maxY - eyeY) / dy;
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }

        if (dz * dz < parallel) {
            if (eyeZ < minZ || eyeZ > maxZ) return false;
        } else {
            double t1 = (minZ - eyeZ) / dz;
            double t2 = (maxZ - eyeZ) / dz;
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }

        // box is behind the eye, out of reach, or the ray grazes past it
        return tMax >= Math.max(tMin, 0.0D) && tMin <= maxDistance;
    }

    // RotationPlace's pass condition: candidate rotations x eye heights, plus a free pass when the
    // eye box itself overlaps the target - nothing to get wrong at that distance
    public static boolean rotationPlaceWouldPass(double eyeX, double eyeZ, double feetY,
                                                  double yaw, double pitch,
                                                  double lastYaw, double lastPitch,
                                                  double minX, double minY, double minZ,
                                                  double maxX, double maxY, double maxZ) {
        for (double h : EYE_HEIGHTS) {
            double ey = feetY + h;

            if (hits(eyeX, ey, eyeZ, yaw, pitch, minX, minY, minZ, maxX, maxY, maxZ)) return true;
            if (hits(eyeX, ey, eyeZ, lastYaw, pitch, minX, minY, minZ, maxX, maxY, maxZ)) return true;
            if (hits(eyeX, ey, eyeZ, lastYaw, lastPitch, minX, minY, minZ, maxX, maxY, maxZ)) {
                return true;
            }

            if (eyeX >= minX && eyeX <= maxX
                && eyeZ >= minZ && eyeZ <= maxZ
                && ey >= minY && ey <= maxY) {
                return true;
            }
        }

        return false;
    }
}
