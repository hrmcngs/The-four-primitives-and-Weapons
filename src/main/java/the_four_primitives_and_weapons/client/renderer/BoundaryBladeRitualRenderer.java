package the_four_primitives_and_weapons.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;
import the_four_primitives_and_weapons.entity.BoundaryBladeRitualEntity;

/** 境界剣の往還演出。鍛えた鉄の剣と、加算合成の剣陣・光柱を演出上の時刻から描く。 */
public class BoundaryBladeRitualRenderer extends EntityRenderer<BoundaryBladeRitualEntity> {
    /** 鍔の高さ: 待機時 / 振りかぶり / 突き立て後 ( 刃は鍔から約1.1ブロック )。 */
    private static final float HOVER = 1.85F, RAISED = 2.3F, PLANTED = 0.78F;
    private static final float BLADE_LENGTH = 1.10F;
    private static final ResourceLocation IRON_TEXTURE = new ResourceLocation(
            TheFourPrimitivesAndWeaponsMod.MODID, "textures/entity/forged_iron.png");
    /** 砕けたクリスタルの数と見た目。剣界の結晶と同じテクスチャを使う。 */
    private static final int SHARDS = 110;
    private static final ResourceLocation SHARD_TEXTURE = new ResourceLocation(
            TheFourPrimitivesAndWeaponsMod.MODID, "textures/block/frosted_corrosion_crystal.png");
    private static final float[][] SHARD_COLORS = {
            {1F, 1F, 1F}, {0.80F, 0.95F, 1F}, {0.62F, 0.88F, 1F}, {0.78F, 0.82F, 1F}, {1F, 0.90F, 0.62F}};

    public BoundaryBladeRitualRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    public void render(BoundaryBladeRitualEntity entity, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffer, int packedLight) {
        float t = entity.timeline(partialTick);
        // クリック待ちの間も止まらない時計。浮遊と陣の回転に使う。
        float clock = entity.tickCount + partialTick;
        float shatter = entity.shatterAge(partialTick);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        if (entity.isArrival()) renderArrival(entity, t, shatter, pose, buffer);
        else renderDeparture(entity, t, clock, shatter, pose, buffer);
        pose.popPose();
    }

    private void renderDeparture(BoundaryBladeRitualEntity entity, float t, float clock, float shatter,
                                 PoseStack pose, MultiBufferSource buffer) {
        float appear = phase(t, 0, BoundaryBladeRitualEntity.GATHER);
        float windup = smooth(phase(t, BoundaryBladeRitualEntity.WINDUP, BoundaryBladeRitualEntity.PLUNGE));
        float plunge = phase(t, BoundaryBladeRitualEntity.PLUNGE, BoundaryBladeRitualEntity.IMPACT);
        // 剣が砕けると、陣と光柱も先に薄れていく。
        float fade = 1F - phase(shatter, 0F, 8F);

        float height = Mth.lerp(easeOut(appear), 0.9F, HOVER) + Mth.sin(clock * 0.2F) * 0.04F * appear * (1F - windup);
        height = Mth.lerp(windup, height, RAISED);
        height = Mth.lerp(plunge * plunge * plunge, height, PLANTED);
        // 白熱した塊が棒に引き伸ばされ、3回叩かれて剣の形になり、冷えて青白い鉄になる。
        float size = easeOut(phase(t, 0, 5));
        float grow = smooth(phase(t, 2, BoundaryBladeRitualEntity.GATHER));
        float forge = 0F, struck = 0F;
        for (int strike : BoundaryBladeRitualEntity.STRIKES) {
            forge += easeOut(phase(t, strike, strike + 3)) / BoundaryBladeRitualEntity.STRIKES.length;
            if (t >= strike) struck = (float) Math.exp(-0.7F * (t - strike));
        }
        float heat = 1F - smooth(phase(t, 10, BoundaryBladeRitualEntity.WINDUP));
        float spin = 540F * (1F - easeOut(phase(t, 0, BoundaryBladeRitualEntity.GATHER)));
        // 叩かれた瞬間に縮み、落下でわずかに伸び、着地で震える。
        float since = t - BoundaryBladeRitualEntity.IMPACT;
        float stretch = since > 0F ? bounce(since) : 1F - 0.05F * struck + 0.10F * Mth.sin(plunge * Mth.PI);
        if (shatter < 0F) renderBlade(pose, buffer, height - 0.04F * struck, spin, size, grow, forge, stretch, sway(since), clock, heat);
        else renderShards(entity, pose, buffer, height, shatter);

        // 剣の描画が終わってから取得する。共有バッファの途中切り替えを避けるため。
        VertexConsumer light = buffer.getBuffer(RenderType.lightning());
        renderFlash(pose, light, height, shatter);

        float circle = easeOut(phase(t, 6, 24));
        renderCircle(pose, light, 1.5F * circle, clock, 0.75F * circle * fade);

        if (t >= BoundaryBladeRitualEntity.IMPACT) {
            shockwave(pose, light, t - BoundaryBladeRitualEntity.IMPACT);
            float gate = easeOut(phase(t, BoundaryBladeRitualEntity.IMPACT, BoundaryBladeRitualEntity.TRAVEL));
            pillar(pose, light, 0.2F + 1.0F * gate, 10F * easeOut(phase(t, BoundaryBladeRitualEntity.IMPACT,
                    BoundaryBladeRitualEntity.IMPACT + 5)), 0.38F * fade);
            pillar(pose, light, 0.08F + 0.25F * gate, 12F * gate, 0.55F * fade);
        }
    }

    private void renderArrival(BoundaryBladeRitualEntity entity, float t, float shatter, PoseStack pose, MultiBufferSource buffer) {
        if (t >= BoundaryBladeRitualEntity.ARRIVE_END) return;
        float fall = phase(t, 0, BoundaryBladeRitualEntity.ARRIVE_IMPACT);
        float fade = 1F - phase(shatter, 0F, 8F);
        float height = Mth.lerp(fall * fall, 10F, PLANTED);
        float landed = t - BoundaryBladeRitualEntity.ARRIVE_IMPACT;
        float stretch = landed > 0F ? bounce(landed) : 1F + 0.10F * (1F - fall);
        if (shatter < 0F) renderBlade(pose, buffer, height, 0F, 1F, 1F, 1F, stretch, sway(landed), t, 0F);
        else renderShards(entity, pose, buffer, height, shatter);

        VertexConsumer light = buffer.getBuffer(RenderType.lightning());
        renderFlash(pose, light, height, shatter);
        if (t < BoundaryBladeRitualEntity.ARRIVE_IMPACT) return;
        float since = t - BoundaryBladeRitualEntity.ARRIVE_IMPACT;
        shockwave(pose, light, since);
        renderCircle(pose, light, 1.3F * easeOut(Math.min(1F, since / 6F)), t, 0.6F * fade);
        pillar(pose, light, 0.25F, 10F, 0.45F * (1F - Math.min(1F, since / 14F)));
    }

    /** 引き伸ばして叩いた鉄の剣。形は ForgedIronBlade が作る。 */
    private static void renderBlade(PoseStack pose, MultiBufferSource buffer, float height, float spin,
                                    float size, float grow, float forge, float stretch, float sway, float clock, float heat) {
        if (size <= 0.01F) return;
        pose.pushPose();
        pose.translate(0F, height, 0F);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.scale(size, size, size);
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(IRON_TEXTURE));
        ForgedIronBlade.build((x, y, z, nx, ny, nz, u, v, r, g, b) ->
                vc.vertex(m, x, y, z).color(r, g, b, 1F).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT).normal(n, nx, ny, nz).endVertex(),
                grow, forge, stretch, sway, clock, heat);
        pose.popPose();
    }

    /** 着地の弾み。縮んでから震えて元の長さへ戻る。 */
    private static float bounce(float since) {
        return since <= 0F ? 1F : 1F - 0.05F * (float) Math.exp(-0.30F * since) * Mth.cos(since * 1.2F);
    }

    /** 刺さった直後だけ、鉄が細かく震える。 */
    private static float sway(float since) { return since <= 0F ? 0F : 0.10F * (float) Math.exp(-0.30F * since); }

    /** 砕ける瞬間だけ刃の形に強く光り、実体から破片への入れ替わりを隠す。 */
    private static void renderFlash(PoseStack pose, VertexConsumer light, float height, float shatter) {
        float alpha = shatter < 0F ? 0F : 0.95F * (1F - phase(shatter, 0F, 3F));
        if (alpha <= 0.01F) return;
        pose.pushPose();
        pose.translate(0F, height, 0F);
        taperedBlade(pose.last().pose(), light, BLADE_LENGTH + 0.05F, 0.10F, 0.045F, 0.8F, 0.95F, 1F, alpha);
        pose.popPose();
    }

    /**
     * 剣がガラスのように一瞬で割れ、薄い破片が勢いよく飛び散って落ちる。
     * 毎フレーム同じ番号から同じ乱数を作るので、粒ごとの状態は持たない。
     */
    private static void renderShards(BoundaryBladeRitualEntity entity, PoseStack pose, MultiBufferSource buffer,
                                     float height, float age) {
        float life = phase(age, 0F, BoundaryBladeRitualEntity.SHATTER);
        if (life >= 1F) return;
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(SHARD_TEXTURE));
        // 割れた瞬間が最も速く、すぐに空気抵抗で失速する。
        float travel = (1F - (float) Math.exp(-0.28F * age)) / 0.28F;
        for (int i = 0; i < SHARDS; i++) {
            int seed = entity.getId() * 31 + i * 97;
            // 柄頭から切先まで。地中に刺さった部分からは出さない。
            float startY = Mth.lerp((i + 0.5F) / SHARDS, height + 0.5F, Math.max(0.05F, height - BLADE_LENGTH));
            float angle = random(seed, 2) * Mth.TWO_PI;
            float speed = 0.08F + 0.30F * random(seed, 3);
            float x = (random(seed, 1) - 0.5F) * 0.12F + Mth.cos(angle) * speed * travel;
            float z = Mth.sin(angle) * speed * travel;
            float y = startY + (random(seed, 4) * 0.28F - 0.06F) * travel - 0.011F * age * age;
            y = Math.max(0.03F, y);

            float end = 0.7F + 0.3F * random(seed, 5);
            float shrink = 1F - phase(life, end - 0.25F, end);
            // 大きな破片は少なく、細かい破片を多くする。
            float r = random(seed, 6);
            float size = (0.022F + 0.065F * r * r) * shrink;
            if (size <= 0.002F) continue;
            float[] color = SHARD_COLORS[(int) (random(seed, 7) * SHARD_COLORS.length)];
            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(Axis.YP.rotationDegrees(random(seed, 8) * 360F + age * (random(seed, 9) - 0.5F) * 70F));
            pose.mulPose(Axis.XP.rotationDegrees(random(seed, 10) * 360F + age * (random(seed, 11) - 0.5F) * 80F));
            glassShard(pose.last().pose(), pose.last().normal(), vc, seed, size, color);
            pose.popPose();
        }
    }

    /** 厚みのない、いびつに尖ったガラス片。両面とも見える。 */
    private static void glassShard(Matrix4f m, Matrix3f n, VertexConsumer vc, int seed, float size, float[] c) {
        float tip = size * (1.6F + 1.4F * random(seed, 12));
        float lean = size * (random(seed, 13) - 0.5F);
        Vector3f normal = new Vector3f(0F, 0F, 1F);
        shardVertex(m, n, vc, -size, -size * random(seed, 14), 0F, 0F, 0.5F, normal, c);
        shardVertex(m, n, vc, lean, -size * 1.1F, 0F, 0.25F, 0.75F, normal, c);
        shardVertex(m, n, vc, size * (0.4F + 0.6F * random(seed, 15)), 0F, 0F, 0.5F, 0.5F, normal, c);
        shardVertex(m, n, vc, lean, tip, 0F, 0.25F, 0F, normal, c);
    }

    private static void shardVertex(Matrix4f m, Matrix3f n, VertexConsumer vc, float x, float y, float z,
                                    float u, float v, Vector3f normal, float[] c) {
        vc.vertex(m, x, y, z).color(c[0], c[1], c[2], 1F).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(n, normal.x, normal.y, normal.z).endVertex();
    }

    /** 番号から決まる 0〜1 の乱数。 */
    private static float random(int seed, int salt) {
        int h = seed * 0x9E3779B1 + salt * 0x85EBCA6B;
        h = (h ^ (h >>> 15)) * 0x2C1B3C6D;
        h = (h ^ (h >>> 12)) * 0x297A2D39;
        return ((h ^ (h >>> 15)) >>> 8) / (float) (1 << 24);
    }

    /** 菱形断面で、先端が尖る刃。 */
    private static void taperedBlade(Matrix4f m, VertexConsumer vc, float length, float w, float d,
                                     float r, float g, float b, float a) {
        float shoulder = -length * 0.86F;
        float[][] ring = {{w, 0}, {0, d}, {-w, 0}, {0, -d}};
        for (int i = 0; i < 4; i++) {
            float[] p = ring[i], q = ring[(i + 1) % 4];
            quad(m, vc, p[0], 0, p[1], a, q[0], 0, q[1], a, q[0], shoulder, q[1], a, p[0], shoulder, p[1], a, r, g, b);
            quad(m, vc, p[0], shoulder, p[1], a, q[0], shoulder, q[1], a, 0, -length, 0, a, 0, -length, 0, a, r, g, b);
        }
    }

    /** 地面の剣陣: 二重円、逆回転する二つの正方形、外周の刻み。 */
    private static void renderCircle(PoseStack pose, VertexConsumer vc, float radius, float t, float alpha) {
        if (radius <= 0.05F || alpha <= 0.01F) return;
        pose.pushPose();
        pose.translate(0F, 0.04F, 0F);
        Matrix4f base = pose.last().pose();
        ring(base, vc, radius * 0.97F, radius, alpha, alpha);
        ring(base, vc, radius * 0.80F, radius * 0.82F, alpha * 0.8F, alpha * 0.8F);
        ring(base, vc, radius * 0.25F, radius * 0.80F, 0F, alpha * 0.18F);
        for (int s = 0; s < 2; s++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees((s == 0 ? t : -t) * 2F + s * 45F));
            Matrix4f m = pose.last().pose();
            for (int i = 0; i < 4; i++) {
                double a0 = Math.PI * 0.5D * i, a1 = a0 + Math.PI * 0.5D;
                stroke(m, vc, Mth.cos((float) a0) * radius * 0.80F, Mth.sin((float) a0) * radius * 0.80F,
                        Mth.cos((float) a1) * radius * 0.80F, Mth.sin((float) a1) * radius * 0.80F, 0.022F, alpha * 0.8F);
            }
            if (s == 0) for (int i = 0; i < 24; i++) {
                float a = Mth.TWO_PI * i / 24F, inner = i % 3 == 0 ? 0.84F : 0.90F;
                stroke(m, vc, Mth.cos(a) * radius * inner, Mth.sin(a) * radius * inner,
                        Mth.cos(a) * radius * 0.96F, Mth.sin(a) * radius * 0.96F, 0.025F, alpha);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    private static void shockwave(PoseStack pose, VertexConsumer vc, float since) {
        float p = since / 10F;
        if (p >= 1F) return;
        pose.pushPose();
        pose.translate(0F, 0.07F, 0F);
        float outer = 0.2F + 2.8F * easeOut(p);
        ring(pose.last().pose(), vc, outer * 0.72F, outer, 0F, 0.9F * (1F - p));
        pose.popPose();
    }

    private static void ring(Matrix4f m, VertexConsumer vc, float inner, float outer, float innerAlpha, float outerAlpha) {
        int segments = 48;
        for (int i = 0; i < segments; i++) {
            float a0 = Mth.TWO_PI * i / segments, a1 = Mth.TWO_PI * (i + 1) / segments;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(m, vc, c0 * inner, 0, s0 * inner, innerAlpha, c1 * inner, 0, s1 * inner, innerAlpha,
                    c1 * outer, 0, s1 * outer, outerAlpha, c0 * outer, 0, s0 * outer, outerAlpha, 0.40F, 0.95F, 1F);
        }
    }

    private static void stroke(Matrix4f m, VertexConsumer vc, float x0, float z0, float x1, float z1, float half, float alpha) {
        float dx = x1 - x0, dz = z1 - z0, len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4F) return;
        float nx = -dz / len * half, nz = dx / len * half;
        quad(m, vc, x0 + nx, 0, z0 + nz, alpha, x1 + nx, 0, z1 + nz, alpha,
                x1 - nx, 0, z1 - nz, alpha, x0 - nx, 0, z0 - nz, alpha, 0.55F, 1F, 1F);
    }

    /** 上へ消えていく円筒の光。 */
    private static void pillar(PoseStack pose, VertexConsumer vc, float radius, float height, float alpha) {
        if (radius <= 0.01F || height <= 0.01F || alpha <= 0.01F) return;
        Matrix4f m = pose.last().pose();
        int segments = 24;
        for (int i = 0; i < segments; i++) {
            float a0 = Mth.TWO_PI * i / segments, a1 = Mth.TWO_PI * (i + 1) / segments;
            float x0 = Mth.cos(a0) * radius, z0 = Mth.sin(a0) * radius, x1 = Mth.cos(a1) * radius, z1 = Mth.sin(a1) * radius;
            quad(m, vc, x0, 0, z0, alpha, x1, 0, z1, alpha, x1, height, z1, 0F, x0, height, z0, 0F, 0.45F, 0.92F, 1F);
        }
    }

    /** lightning は裏面カリングが有効なので、表裏の両方を出力する。 */
    private static void quad(Matrix4f m, VertexConsumer vc,
                             float x0, float y0, float z0, float a0, float x1, float y1, float z1, float a1,
                             float x2, float y2, float z2, float a2, float x3, float y3, float z3, float a3,
                             float r, float g, float b) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a0).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a1).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a2).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a3).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a3).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a2).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a1).endVertex();
        vc.vertex(m, x0, y0, z0).color(r, g, b, a0).endVertex();
    }

    private static float phase(float t, float from, float to) { return Mth.clamp((t - from) / (to - from), 0F, 1F); }
    private static float smooth(float p) { return p * p * (3F - 2F * p); }
    private static float easeOut(float p) { float q = 1F - p; return 1F - q * q * q; }

    @Override
    public ResourceLocation getTextureLocation(BoundaryBladeRitualEntity entity) { return InventoryMenu.BLOCK_ATLAS; }
}
