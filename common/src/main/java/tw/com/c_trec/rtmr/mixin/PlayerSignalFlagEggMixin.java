package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.item.flag.ItemSignalFlag;

/**
 * signal flag easter egg: a hit with an easter-egg flag does its full damage (114514 / 228922); the attack damage
 * attribute would stop at 2048. Players in creative mode are hurt by it like the others.
 */
@Mixin(Player.class)
public abstract class PlayerSignalFlagEggMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/world/entity/ai/attributes/Attribute;)D"))
    private double rtmr$eggDamage(Player self, Attribute attribute, Operation<Double> original) {
        if (attribute == Attributes.ATTACK_DAMAGE) {
            ItemStack stack = self.getMainHandItem();
            if (ItemSignalFlag.isEgg(stack)) return ItemSignalFlag.eggDamage(((ItemSignalFlag) stack.getItem()).color);
        }
        return original.call(self, attribute);
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;invulnerable:Z"))
    private boolean rtmr$eggHurtsCreative(boolean invulnerable, DamageSource source) {
        return invulnerable && !ItemSignalFlag.isEggHit(source);
    }
}
