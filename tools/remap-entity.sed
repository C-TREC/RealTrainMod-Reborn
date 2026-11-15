# 1.12 Entity / NBT member names -> 1.20.4 Mojang (reads only; assignments become compile errors, fix by hand)
s/\.world\.isRemote/.level().isClientSide/g
s/\bworld\.isRemote\b/world.isClientSide/g
s/getEntityWorld()\.isRemote/level().isClientSide/g
s/getEntityWorld()/level()/g
s/this\.world\b/this.level()/g
s/\.posX\b/.getX()/g
s/\.posY\b/.getY()/g
s/\.posZ\b/.getZ()/g
s/\.prevPosX\b/.xo/g
s/\.prevPosY\b/.yo/g
s/\.prevPosZ\b/.zo/g
s/\.lastTickPosX\b/.xOld/g
s/\.lastTickPosY\b/.yOld/g
s/\.lastTickPosZ\b/.zOld/g
s/\.rotationYaw\b/.getYRot()/g
s/\.rotationPitch\b/.getXRot()/g
s/\.prevRotationYaw\b/.yRotO/g
s/\.prevRotationPitch\b/.xRotO/g
s/\.getEntityId()/.getId()/g
s/\.isDead\b/.isRemoved()/g
s/\.ticksExisted\b/.tickCount/g
s/getDataManager()/getEntityData()/g
s/\bDataParameter</EntityDataAccessor</g
s/EntityDataManager\.<\([A-Za-z]*\)>createKey(/SynchedEntityData.<\1>defineId(/g
s/EntityDataManager\.createKey(/SynchedEntityData.defineId(/g
s/DataSerializers\.VARINT/EntityDataSerializers.INT/g
s/\bDataSerializers\./EntityDataSerializers./g
s/import net\.minecraft\.network\.datasync\.DataParameter;/import net.minecraft.network.syncher.EntityDataAccessor;/
s/import net\.minecraft\.network\.datasync\.DataSerializers;/import net.minecraft.network.syncher.EntityDataSerializers;/
s/import net\.minecraft\.network\.datasync\.EntityDataManager;/import net.minecraft.network.syncher.SynchedEntityData;/
s/\.getEntityByID(/.getEntity(/g
s/\.spawnEntity(/.addFreshEntity(/g
s/\.setTag(/.put(/g
s/\.setInteger(/.putInt(/g
s/\.getInteger(/.getInt(/g
s/\.setBoolean(/.putBoolean(/g
s/\.setByte(/.putByte(/g
s/\.setShort(/.putShort(/g
s/\.setLong(/.putLong(/g
s/\.setFloat(/.putFloat(/g
s/\.setDouble(/.putDouble(/g
s/\.setString(/.putString(/g
s/\.getCompoundTag(/.getCompound(/g
s/\.hasKey(/.contains(/g
s/\.removeTag(/.remove(/g
s/\.hasNoTags()/.isEmpty()/g
s/\.getTagList(/.getList(/g
s/\.tagCount()/.size()/g
s/\.getCompoundTagAt(/.getCompound(/g
s/\.appendTag(/.add(/g
s/\.getUniqueID()/.getUUID()/g
s/import net\.minecraft\.entity\.EntityLivingBase;/import net.minecraft.world.entity.LivingEntity;/
s/\bEntityLivingBase\b/LivingEntity/g
s/import net\.minecraft\.entity\.MoverType;/import net.minecraft.world.entity.MoverType;/
s/import net\.minecraft\.util\.EnumHand;/import net.minecraft.world.InteractionHand;/
s/\bEnumHand\b/InteractionHand/g
s/import net\.minecraft\.util\.DamageSource;/import net.minecraft.world.damagesource.DamageSource;/
s/import net\.minecraft\.crash\.CrashReportCategory;/import net.minecraft.CrashReportCategory;/
s/import net\.minecraft\.util\.math\.ChunkPos;/import net.minecraft.world.level.ChunkPos;/
s/import net\.minecraft\.util\.math\.RayTraceResult;/import net.minecraft.world.phys.HitResult;/
s/import net\.minecraft\.world\.WorldServer;/import net.minecraft.server.level.ServerLevel;/
s/\bWorldServer\b/ServerLevel/g
s/\.isSneaking()/.isShiftKeyDown()/g
