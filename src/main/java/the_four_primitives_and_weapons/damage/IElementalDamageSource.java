package the_four_primitives_and_weapons.damage;

/**
 * DamageSourceに属性を追加するためのインターフェース
 * ElementalDamageSourceが直接実装します。従来のDamageSourceMixinとも互換です。
 */
public interface IElementalDamageSource {
    /**
     * 属性タイプを取得
     */
    ElementType getElementType();

    /**
     * 属性タイプを設定
     */
    void setElementType(ElementType type);

    /**
     * 属性レベルを取得
     */
    int getElementLevel();

    /**
     * 属性レベルを設定
     */
    void setElementLevel(int level);
}
