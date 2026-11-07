package net.venomous.utils;

// where to point when placing against a face, and whether placing is legal at all. no minecraft types.
// aim at the centre of the clicked face, not the block centre: while bridging the eye is above and
// behind the cell, a centre ray enters through a face the player is not addressing and can resolve
// onto air. not the point nearest the eye either - the slide is clamped to the face, so when the
// eye crosses the face plane the offset flips sign. a live run alternated 62.5/56.9 degrees per
// tick and every flip flagged RotationPlace
public final class ScaffoldAim {
    private ScaffoldAim() {
    }

    // getPlaceSide returns null whenever no face has support: routine mid-jump and when the bridge
    // is first extended. fall back to the block centre (a null deref here once crashed the client)
    public static double[] aimPoint(double blockX, double blockY, double blockZ, double[] normal,
                                    double halfExtent) {
        if (normal == null) {
            return new double[] {blockX + 0.5, blockY + 0.5, blockZ + 0.5};
        }

        return clickPoint(blockX, blockY, blockZ, normal, halfExtent);
    }

    // canPlace only answers "is the cell free", true even with no support neighbour on any face;
    // placing there is grim's AirLiquidPlace plus an endless retry on a dead cell
    public static boolean hasSupport(boolean canPlace, boolean hasSide) {
        return canPlace && hasSide;
    }

    // centre of the face the placement shares with its support. the normal points from the placed
    // block towards the support, so support = pos + normal; read the other way the aim lands a full
    // block past the target. same expression BlockUtils.place builds its hit vector with
    public static double[] clickPoint(double blockX, double blockY, double blockZ, double[] normal,
                                      double halfExtent) {
        return new double[] {
            blockX + 0.5 + normal[0] * halfExtent,
            blockY + 0.5 + normal[1] * halfExtent,
            blockZ + 0.5 + normal[2] * halfExtent
        };
    }

    // pitch that looks at a point from an eye, independent of yaw: the yaw belongs to the player
    // (grim's movement prediction), the pitch is the only axis the module can spend.
    // positive = looking down, as minecraft stores it
    public static float pitchToPoint(double eyeX, double eyeY, double eyeZ,
                                      double pointX, double pointY, double pointZ) {
        double dx = pointX - eyeX;
        double dy = pointY - eyeY;
        double dz = pointZ - eyeZ;

        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-6D) {
            // straight up or down, no horizontal direction
            return dy > 0.0D ? -90.0F : 90.0F;
        }

        return (float) -Math.toDegrees(Math.atan2(dy, horizontal));
    }
}
