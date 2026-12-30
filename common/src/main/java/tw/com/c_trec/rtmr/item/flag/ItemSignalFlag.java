package tw.com.c_trec.rtmr.item.flag;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A hand signal flag (手旗), red or green. It is held furled or unfurled; the state is
 * kept on the stack ({@link #isUnfurled}) so every player sees it, and it is changed from the flag wheel
 * (middle mouse while holding a flag, {@code SignalFlagWheelScreen}) through {@link PacketSignalFlag}.
 */
public class ItemSignalFlag extends Item {
    public enum Color {
        RED, GREEN
    }

    private static final String TAG_UNFURLED = "Unfurled";
    private static final String TAG_ACTION = "Action";
    /** easter egg (SignalFlagEgg): this pair of flags hits with {@link #eggDamage} */
    private static final String TAG_EGG = "RtmrEgg";
    /** attack damage of a flag (the player's 1 + 5), as Minecraft shows it */
    public static final double DAMAGE = 6.0D;

    public final Color color;

    public ItemSignalFlag(Color color) {
        super(new Item.Properties().stacksTo(1));
        this.color = color;
    }

    public static boolean isFlag(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemSignalFlag;
    }

    public static boolean isUnfurled(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(TAG_UNFURLED);
    }

    public static void setUnfurled(ItemStack stack, boolean unfurled) {
        if (unfurled) {
            stack.getOrCreateTag().putBoolean(TAG_UNFURLED, true);
        } else if (stack.getTag() != null) {
            stack.getTag().remove(TAG_UNFURLED);
            if (stack.getTag().isEmpty()) stack.setTag(null);
        }
    }

    /** the flag signal the holder is giving (an action id such as "rtm:stop", "" for none), kept on every flag they hold */
    public static String getAction(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? "" : tag.getString(TAG_ACTION);
    }

    public static void setAction(ItemStack stack, String action) {
        if (action != null && !action.isEmpty()) {
            stack.getOrCreateTag().putString(TAG_ACTION, action);
        } else if (stack.getTag() != null) {
            stack.getTag().remove(TAG_ACTION);
            if (stack.getTag().isEmpty()) stack.setTag(null);
        }
    }

    /** the usual attack damage: 6 in the main hand, like a sword's, shown on the item */
    @Override
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(net.minecraft.world.entity.EquipmentSlot slot) {
        return this.damageModifiers(slot, DAMAGE);
    }

    /**
     * Forge (IForgeItem) per stack: an easter-egg flag shows its own damage the way a weapon's is shown ("228922 Attack
     * Damage"): the modifier has the base attack damage id itself, which the tooltip only finds by identity
     */
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot slot, ItemStack stack) {
        return this.damageModifiers(slot, isEgg(stack) ? eggDamage(this.color) : DAMAGE);
    }

    /** Fabric (FabricItem) per stack: as the Forge one */
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot) {
        return this.damageModifiers(slot, isEgg(stack) ? eggDamage(this.color) : DAMAGE);
    }

    private com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> damageModifiers(net.minecraft.world.entity.EquipmentSlot slot, double damage) {
        if (slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND) return super.getDefaultAttributeModifiers(slot);
        return com.google.common.collect.ImmutableMultimap.of(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", damage - 1.0D,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
    }

    /** easter-egg flags from older versions keep their damage as a stack modifier ("+228921"): taken off */
    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && isEgg(stack) && stack.getTag() != null && stack.getTag().contains("AttributeModifiers")) {
            stack.getTag().remove("AttributeModifiers");
        }
    }

    /** easter egg damage of this colour: red 114514, green 228922 */
    public static double eggDamage(Color color) {
        return color == Color.RED ? 114514.0D : 228922.0D;
    }

    /** easter-egg flags shine like enchanted items */
    @Override
    public boolean isFoil(ItemStack stack) {
        return isEgg(stack) || super.isFoil(stack);
    }

    public static boolean isEgg(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return isFlag(stack) && tag != null && tag.getBoolean(TAG_EGG);
    }

    /**
     * this flag becomes an easter-egg flag (its damage comes from {@link #getAttributeModifiers}; the hit itself bypasses
     * the attribute's 2048 cap, PlayerSignalFlagEggMixin)
     */
    public static void makeEgg(ItemStack stack) {
        if (!isFlag(stack) || isEgg(stack)) return;
        stack.getOrCreateTag().putBoolean(TAG_EGG, true);
    }

    /** the damage of a player who strikes with an easter-egg flag */
    public static boolean isEggHit(DamageSource source) {
        return source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() instanceof Player player && isEgg(player.getMainHandItem());
    }

    /** the flag of {@code color} in either hand, or EMPTY */
    public static ItemStack flagOf(net.minecraft.world.entity.LivingEntity entity, Color color) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = entity.getItemInHand(hand);
            if (s.getItem() instanceof ItemSignalFlag f && f.color == color) return s;
        }
        return ItemStack.EMPTY;
    }

    /**
     * Forge (IForgeItem): unfurling or furling a flag in the hand is not a new item, so the hand does not lower and
     * raise it again. Only the furled / unfurled state and the signal differ between the stacks then.
     */
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !sameFlag(oldStack, newStack);
    }

    /** Fabric (FabricItem): as {@link #shouldCauseReequipAnimation} */
    public boolean allowNbtUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return !sameFlag(oldStack, newStack);
    }

    private static boolean sameFlag(ItemStack a, ItemStack b) {
        if (a.getItem() != b.getItem() || a.getCount() != b.getCount()) return false;
        ItemStack x = a.copy(), y = b.copy();
        setUnfurled(x, false);
        setUnfurled(y, false);
        setAction(x, "");
        setAction(y, "");
        return ItemStack.isSameItemSameTags(x, y);
    }
}
