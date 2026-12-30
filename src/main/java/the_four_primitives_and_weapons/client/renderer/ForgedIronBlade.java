package the_four_primitives_and_weapons.client.renderer;

/**
 * 青白い鉄を引き伸ばし、叩いて形にした剣。原点が鍔、刃は -Y、柄は +Y。
 * 寸法は MOD の鉄の剣 ( minecraft:item/iron_sword の3Dモデル ) を手に持った時の大きさに合わせ、
 * 槌で叩いた幅と厚みの揺らぎを足している。描画APIには依存せず、頂点を Sink へ渡すだけ。
 */
final class ForgedIronBlade {
    /** 四角形を4頂点ずつ受け取る。 */
    interface Sink {
        void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v, float r, float g, float b);
    }

    /** 完成形の箱: 中心x, 上端y, 下端y, 半幅, 半厚, 明るさ。段を見せたい両刃と切先だけに使う。 */
    private static final float[][] PARTS = {
            {0.0325F, -0.010F, -0.470F, 0.0104F, 0.0066F, 1F}, {0.0308F, -0.470F, -0.994F, 0.0092F, 0.0061F, 0.98F},
            {-0.0330F, -0.010F, -0.400F, 0.0102F, 0.0065F, 0.98F}, {-0.0310F, -0.400F, -0.994F, 0.0094F, 0.0061F, 1F},
            {0F, -0.994F, -1.042F, 0.0315F, 0.0063F, 1F}, {0F, -1.042F, -1.072F, 0.0215F, 0.0062F, 1F},
            {0F, -1.072F, -1.100F, 0.0120F, 0.0056F, 1F}};
    // 以下は四角い筒の断面: 中心x, y, 前後のずれ, 半幅 ( 太さ ), 半厚。
    /** 刀身の中央。切先へ向かって細く薄くなる。両刃の内側 ( 約0.0225 ) より細くすると隙間が開く。 */
    private static final float[][] BLADE = {
            {0F, -0.010F, 0F, 0.0262F, 0.0150F}, {0F, -0.320F, 0F, 0.0242F, 0.0142F},
            {0F, -0.680F, 0F, 0.0240F, 0.0128F}, {0F, -1.010F, 0F, 0.0228F, 0.0060F}};
    /** 柄から、鍔へ引き寄せられて広がる刀身の根元まで。 */
    private static final float[][] GRIP = {
            {0F, 0.354F, 0F, 0.0010F, 0.0010F}, {0F, 0.350F, 0F, 0.0250F, 0.0255F}, {0F, 0.210F, 0F, 0.0225F, 0.0232F},
            {0F, 0.075F, 0F, 0.0275F, 0.0270F}, {0F, 0.024F, 0F, 0.0400F, 0.0345F}, {0F, -0.022F, 0F, 0.0510F, 0.0330F},
            {0F, -0.110F, 0F, 0.0425F, 0.0100F}};
    /** 鍔。根元で急にくびれ、そこから長く細く伸びる。左右の長さと、ゆるい波は揃えない。 */
    private static final float[][] GUARD_RIGHT = {
            {0.000F, 0.000F, 0.000F, 0.0300F, 0.0280F}, {0.040F, 0.002F, 0.000F, 0.0235F, 0.0275F},
            {0.090F, 0.004F, 0.001F, 0.0112F, 0.0155F}, {0.185F, -0.017F, -0.004F, 0.0062F, 0.0075F},
            {0.262F, -0.002F, 0.000F, 0.0012F, 0.0016F}};
    private static final float[][] GUARD_LEFT = {
            {0.000F, 0.000F, 0.000F, 0.0300F, 0.0280F}, {-0.037F, -0.004F, 0.000F, 0.0255F, 0.0280F},
            {-0.082F, -0.014F, -0.002F, 0.0122F, 0.0165F}, {-0.150F, -0.003F, 0.003F, 0.0064F, 0.0082F},
            {-0.222F, 0.006F, 0.001F, 0.0012F, 0.0016F}};
    /** 菱形の柄頭: 中心y, 半分の対角線, 半厚。 */
    private static final float POMMEL_Y = 0.385F, POMMEL_SIZE = 0.047F, POMMEL_DEPTH = 0.027F;
    private static final float TIP = 1.10F, GUARD = 0.26F, HANDLE = 0.43F, BLOB = 0.11F;
    /** 1ブロックあたりのテクスチャの繰り返し ( 16px )。MOD の剣とドットの粗さを揃える。 */
    private static final float TEXELS = 4F;

    private final Sink sink;
    private final float grow, forge, stretch, sway, clock, heat;

    private ForgedIronBlade(Sink sink, float grow, float forge, float stretch, float sway, float clock, float heat) {
        this.sink = sink;
        this.grow = grow;
        this.forge = forge;
        this.stretch = stretch;
        this.sway = sway;
        this.clock = clock;
        this.heat = heat;
    }

    /**
     * @param grow    0 = 白熱した塊, 1 = 引き伸ばした棒
     * @param forge   0 = 棒のまま, 1 = 叩き終えた剣。根元から切先へ順に形になる
     * @param stretch 刃の長さの倍率
     * @param sway    刃先と柄頭の揺れ幅
     * @param heat    0 = 冷えた鉄, 1 = 白熱
     */
    static void build(Sink sink, float grow, float forge, float stretch, float sway, float clock, float heat) {
        ForgedIronBlade mesh = new ForgedIronBlade(sink, grow, forge, stretch, sway, clock, heat);
        for (int i = 0; i < PARTS.length; i++) mesh.part(PARTS[i], i);
        mesh.drawnBar(BLADE, 0);
        mesh.drawnBar(GRIP, 1);
        mesh.drawnBar(GUARD_RIGHT, 2);
        mesh.drawnBar(GUARD_LEFT, 5);
        mesh.pommel();
    }

    /** その高さでの棒の太さ。塊の間は丸く、伸びるほど細い先細りの棒になる。 */
    private float rod(float y) {
        float q = Math.min(1F, y < 0F ? -y / TIP : y / HANDLE);
        float blob = BLOB * (float) Math.sqrt(1F - q * q);
        float bar = y < 0F ? 0.034F - 0.018F * q : 0.032F - 0.006F * q;
        return lerp(grow, blob, bar);
    }

    /** 塊の間は縮めておき、伸びるにつれて本来の高さへ引き出す。 */
    private float pull(float y) {
        float blob = y < 0F ? y / TIP * BLOB : y / HANDLE * BLOB;
        float out = lerp(grow, blob, y);
        return out < 0F ? out * stretch : out;
    }

    private float forged(float y) {
        float p = clamp(forge * 1.7F - 0.7F * Math.min(1F, Math.abs(y) / TIP));
        return p * p * (3F - 2F * p);
    }

    /**
     * 断面を共有する四角い筒。箱と違って継ぎ目に段が付かず、引き伸ばした一続きの鉄に見える。
     * 横へ伸びる腕は、外の部分ほど遅れて引き出される。
     */
    private void drawnBar(float[][] curve, int seed) {
        int n = curve.length;
        // 縦の筒 ( 刀身と柄 ) は棒の表面そのもの。横の腕は叩くまで棒の中に隠しておく。
        boolean upright = curve[n - 1][0] == 0F;
        float[][][] ring = new float[n][4][];
        float[] middle = new float[n];
        for (int i = 0; i < n; i++) {
            float[] row = curve[i], before = curve[Math.max(0, i - 1)], after = curve[Math.min(n - 1, i + 1)];
            float shape = drawn(row[0], forged(row[1])), rod = rod(row[1]) * (upright ? 1F : 0.7F);
            float tx = after[0] - before[0], ty = after[1] - before[1];
            float length = (float) Math.sqrt(tx * tx + ty * ty);
            float nx = -ty / length, ny = tx / length;
            float across = lerp(shape, upright ? rod : Math.min(rod, row[3]), row[3]), depth = lerp(shape, upright ? rod : Math.min(rod, row[4]), row[4]);
            float x = row[0] * shape, y = pull(row[1]), z = row[2] * shape;
            middle[i] = y;
            for (int k = 0; k < 4; k++) {
                float a = k == 0 || k == 3 ? across : -across, d = k < 2 ? depth : -depth;
                ring[i][k] = new float[]{x + nx * a, y + ny * a, z + d};
            }
        }
        float along = seed * 0.3125F;
        for (int i = 0; i + 1 < n; i++) {
            float dx = curve[i + 1][0] - curve[i][0], dy = curve[i + 1][1] - curve[i][1];
            // 槌の跡も引いた方向へ伸ばし、筋に見せる。
            float next = along + (float) Math.sqrt(dx * dx + dy * dy) * TEXELS * 0.35F;
            for (int k = 0; k < 4; k++) {
                int m = (k + 1) % 4;
                quad(ring[i][k], ring[i][m], ring[i + 1][m], ring[i + 1][k], along, next,
                        ((k & 1) == 0 ? 0.95F : 0.84F) * (upright && curve[i + 1][1] > 0.05F ? 0.88F : 1F), (middle[i] + middle[i + 1]) * 0.5F);
            }
            along = next;
        }
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, float along, float next, float shade, float height) {
        float ux = b[0] - a[0] + c[0] - d[0], uy = b[1] - a[1] + c[1] - d[1], uz = b[2] - a[2] + c[2] - d[2];
        float vx = d[0] - a[0] + c[0] - b[0], vy = d[1] - a[1] + c[1] - b[1], vz = d[2] - a[2] + c[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float length = Math.max(1.0E-9F, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
        nx /= length; ny /= length; nz /= length;
        float[] color = color(shade, height);
        float width = (float) Math.sqrt(ux * ux + uy * uy + uz * uz) * 0.5F * TEXELS;
        float[][] corners = {a, b, c, d};
        for (int i = 0; i < 4; i++)
            sink.vertex(corners[i][0], corners[i][1], corners[i][2], nx, ny, nz,
                    i == 1 || i == 2 ? width : 0F, i < 2 ? along : next, color[0], color[1], color[2]);
    }

    /** 外の部分ほど遅れて引き出される割合。 */
    private static float drawn(float x, float shape) {
        return clamp(shape * 1.7F - 0.7F * Math.abs(x) / GUARD);
    }

    private void part(float[] part, int index) {
        float middle = (part[1] + part[2]) * 0.5F, shape = forged(middle), rod = rod(middle);
        // 叩く前の両刃は棒の中に隠れていて、叩かれると横へ広がる。
        float inside = part[0] == 0F ? 1F : 0.45F;
        float hx = lerp(shape, rod * inside, part[3]), hz = lerp(shape, rod * inside, part[4]);
        float top = pull(part[1]), bottom = pull(part[2]);
        float[] c = bend(part[0] * shape, (top + bottom) * 0.5F);
        box(c, hx, Math.max(0.002F, (top - bottom) * 0.5F), hz, 0F, part[5], index);
    }

    private void pommel() {
        float shape = forged(POMMEL_Y), rod = rod(POMMEL_Y);
        float half = lerp(shape, rod, POMMEL_SIZE * 0.7071F);
        box(bend(0F, pull(POMMEL_Y)), half, lerp(shape, 0.040F, half), lerp(shape, rod, POMMEL_DEPTH), 45F * shape, 0.95F, PARTS.length);
    }

    private float[] bend(float x, float y) {
        float amount = sway * y * y;
        return new float[]{x + amount * (float) Math.sin(clock * 1.6F), y, amount * 0.5F * (float) Math.cos(clock * 1.3F)};
    }

    private void box(float[] c, float hx, float hy, float hz, float roll, float tone, int index) {
        double a = Math.toRadians(roll);
        float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
        float[] x = {cos, sin, 0F}, y = {-sin, cos, 0F}, z = {0F, 0F, 1F};
        // 箱ごとに模様をずらし、同じ槌の跡が並ばないようにする。
        float shift = index * 0.3125F;
        face(c, z, x, y, hz, hx, hy, tone, shift);
        face(c, z, x, y, -hz, hx, hy, tone, shift + 0.5F);
        face(c, x, z, y, hx, hz, hy, tone * 0.88F, shift);
        face(c, x, z, y, -hx, hz, hy, tone * 0.80F, shift);
        face(c, y, x, z, hy, hx, hz, tone, shift);
        face(c, y, x, z, -hy, hx, hz, tone * 0.74F, shift);
    }

    /** 向き n へ out だけ離れた、ha×hb の平らな面。 */
    private void face(float[] c, float[] n, float[] a, float[] b, float out, float ha, float hb, float shade, float shift) {
        float sign = Math.signum(out);
        float[] color = color(shade, c[1]);
        for (int i = 0; i < 4; i++) {
            float s = i == 0 || i == 3 ? -ha : ha, t = i < 2 ? -hb : hb;
            sink.vertex(c[0] + n[0] * out + a[0] * s + b[0] * t, c[1] + n[1] * out + a[1] * s + b[1] * t,
                    c[2] + n[2] * out + a[2] * s + b[2] * t, n[0] * sign, n[1] * sign, n[2] * sign,
                    shift + s * TEXELS, shift + (c[1] + t) * TEXELS, color[0], color[1], color[2]);
        }
    }

    /** 青白い鉄。先端から冷え、影は灰色にせず青く沈める。 */
    private float[] color(float shade, float height) {
        float hot = clamp(heat * 1.4F - 0.4F * Math.min(1F, Math.abs(height) / TIP));
        return new float[]{lerp(hot, 0.92F * shade * (0.45F + 0.55F * shade), 0.94F), lerp(hot, 0.97F * shade, 1F),
                lerp(hot, 0.6F + 0.4F * shade, 1F)};
    }

    private static float lerp(float p, float a, float b) { return a + (b - a) * p; }
    private static float clamp(float v) { return v < 0F ? 0F : Math.min(v, 1F); }
}
