/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm;

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.entity.EntityATC;
import jp.ngt.rtm.entity.EntityBumpingPost;
import jp.ngt.rtm.entity.EntityTrainDetector;
import jp.ngt.rtm.entity.npc.EntityMotorman;
import jp.ngt.rtm.entity.npc.EntityNPC;
import jp.ngt.rtm.entity.train.*;
import tw.com.c_trec.rtmr.entity.train.*;
import jp.ngt.rtm.entity.train.parts.EntityFloor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * 1.12 RTMEntity. Entity ids are {@code rtm:<1.12 registry name>}, tracking range / update frequency / velocity
 * updates as in 1.12. The 1.12 network ids (getNextId) are kept in the call order although 1.20 does not use them.
 * <p>
 * All 1.12 RTM entities are registered.
 */
public final class RTMEntity {
    public static final byte FREQ_VEHICLE = 2;
    public static final byte FREQ_INSTALLED = 10;

    private static short nextId;
    private static final short RANGE = 1024;

    public static EntityType<EntityFloor> FLOOR;
    public static EntityType<EntityBogie> BOGIE;
    public static EntityType<EntityTrainElectricCar> ELECTRIC_CAR;
    public static EntityType<EntityTrainDieselCar> DIESEL_CAR;
    public static EntityType<EntityTrainTest> TEST_CAR;
    public static EntityType<EntityFreightCar> FREIGHT_CAR;
    public static EntityType<EntityTanker> TANKER;
    public static EntityType<EntityATC> ATC;
    public static EntityType<EntityTrainDetector> TRAIN_DETECTOR;
    public static EntityType<EntityBumpingPost> BUMPING_POST;
    public static EntityType<EntityMotorman> MOTORMAN;
    public static EntityType<EntityNPC> NPC;
    public static EntityType<jp.ngt.rtm.entity.EntityBullet> BULLET;
    /** registered size 0.6 x 1.8: the 1.12 Entity default kept by cargo built from an item / freight car (see EntityCargo) */
    public static EntityType<jp.ngt.rtm.entity.train.parts.EntityContainer> CONTAINER;
    public static EntityType<jp.ngt.rtm.entity.train.parts.EntityArtillery> ARTILLERY;
    public static EntityType<jp.ngt.rtm.entity.train.parts.EntityTie> TIE;
    public static EntityType<jp.ngt.rtm.entity.fluid.EntityFluid> FLUID;
    public static EntityType<jp.ngt.rtm.entity.EntityMMBoundingBox> MMBB;
    public static EntityType<jp.ngt.rtm.entity.vehicle.EntityCar> CAR;
    public static EntityType<jp.ngt.rtm.entity.vehicle.EntityShip> SHIP;
    public static EntityType<jp.ngt.rtm.entity.vehicle.EntityPlane> PLANE;
    public static EntityType<jp.ngt.rtm.entity.vehicle.EntityTrolley> TROLLEY;
    public static EntityType<jp.ngt.rtm.entity.vehicle.EntityLift> LIFT;

    public static void init() {
        BULLET = NGTRegHandler.register(jp.ngt.rtm.entity.EntityBullet.class, jp.ngt.rtm.entity.EntityBullet::new, "bullet", "RTM.E.Bullet", getNextId(), 256, 3, true, RTMCore.MODID, 0.05F, 0.05F);
        MMBB = NGTRegHandler.register(jp.ngt.rtm.entity.EntityMMBoundingBox.class, jp.ngt.rtm.entity.EntityMMBoundingBox::new, "mmbb", "RTM.E.MMBB", getNextId(), 160, Integer.MAX_VALUE, false, RTMCore.MODID, 1.0F, 1.0F);
        FLUID = NGTRegHandler.register(jp.ngt.rtm.entity.fluid.EntityFluid.class, jp.ngt.rtm.entity.fluid.EntityFluid::new, "fluid", "RTM.E.Fluid", getNextId(), 256, 3, true, RTMCore.MODID, jp.ngt.rtm.entity.fluid.EntityFluid.SIZE, jp.ngt.rtm.entity.fluid.EntityFluid.SIZE);

        MOTORMAN = NGTRegHandler.register(EntityMotorman.class, EntityMotorman::new, "motorman", "RTM.E.Motorman", getNextId(), RANGE, 3, true, RTMCore.MODID, 0.6F, 1.8F);
        dev.architectury.registry.level.entity.EntityAttributeRegistry.register(() -> MOTORMAN, EntityNPC::createAttributes);
        NPC = NGTRegHandler.register(EntityNPC.class, EntityNPC::new, "npc", "RTM.E.NPC", getNextId(), RANGE, 3, true, RTMCore.MODID, 0.6F, 1.8F);
        dev.architectury.registry.level.entity.EntityAttributeRegistry.register(() -> NPC, EntityNPC::createAttributes);
        tw.com.c_trec.rtmr.entity.npc.NPCGuns.init();

        ATC = NGTRegHandler.register(EntityATC.class, EntityATC::new, "atc", "RTM.E.ATC", getNextId(), 160, FREQ_INSTALLED, false, RTMCore.MODID, 1.0F, 0.0625F);
        TRAIN_DETECTOR = NGTRegHandler.register(EntityTrainDetector.class, EntityTrainDetector::new, "train_detector", "RTM.E.TrainDetector", getNextId(), 160, FREQ_INSTALLED, false, RTMCore.MODID, 1.0F, 0.0625F);
        BUMPING_POST = NGTRegHandler.register(EntityBumpingPost.class, EntityBumpingPost::new, "bumping_post", "RTM.E.BumpingPost", getNextId(), 160, FREQ_INSTALLED, false, RTMCore.MODID, 1.5F, 1.5F);

        FLOOR = NGTRegHandler.register(EntityFloor.class, EntityFloor::new, "floor", "RTM.E.Floor", getNextId(), RANGE, FREQ_VEHICLE, false, RTMCore.MODID, 1.0F, 0.0625F);
        BOGIE = NGTRegHandler.register(EntityBogie.class, EntityBogie::new, "bogie", "RTM.E.Bogie", getNextId(), RANGE, FREQ_VEHICLE, false, RTMCore.MODID, EntityTrainBase.TRAIN_WIDTH, EntityTrainBase.TRAIN_HEIGHT);
        CONTAINER = NGTRegHandler.register(jp.ngt.rtm.entity.train.parts.EntityContainer.class, jp.ngt.rtm.entity.train.parts.EntityContainer::new, "container", "RTM.E.Container", getNextId(), 160, FREQ_VEHICLE, false, RTMCore.MODID, 0.6F, 1.8F);
        ARTILLERY = NGTRegHandler.register(jp.ngt.rtm.entity.train.parts.EntityArtillery.class, jp.ngt.rtm.entity.train.parts.EntityArtillery::new, "artillery", "RTM.E.Artillery", getNextId(), 160, FREQ_VEHICLE, false, RTMCore.MODID, 0.6F, 1.8F);
        TIE = NGTRegHandler.register(jp.ngt.rtm.entity.train.parts.EntityTie.class, jp.ngt.rtm.entity.train.parts.EntityTie::new, "tie", "RTM.E.Tie", getNextId(), 160, FREQ_VEHICLE, false, RTMCore.MODID, 0.6F, 1.8F);

        CAR = NGTRegHandler.register(jp.ngt.rtm.entity.vehicle.EntityCar.class, jp.ngt.rtm.entity.vehicle.EntityCar::new, "car", "RTM.E.Car", getNextId(), 160, FREQ_VEHICLE, true, RTMCore.MODID, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE);
        SHIP = NGTRegHandler.register(jp.ngt.rtm.entity.vehicle.EntityShip.class, jp.ngt.rtm.entity.vehicle.EntityShip::new, "ship", "RTM.E.Ship", getNextId(), 160, FREQ_VEHICLE, true, RTMCore.MODID, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE);
        PLANE = NGTRegHandler.register(jp.ngt.rtm.entity.vehicle.EntityPlane.class, jp.ngt.rtm.entity.vehicle.EntityPlane::new, "plane", "RTM.E.Plane", getNextId(), 160, FREQ_VEHICLE, true, RTMCore.MODID, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE);
        TROLLEY = NGTRegHandler.register(jp.ngt.rtm.entity.vehicle.EntityTrolley.class, jp.ngt.rtm.entity.vehicle.EntityTrolley::new, "trolley", "RTM.E.Trolley", getNextId(), 160, FREQ_VEHICLE, true, RTMCore.MODID, 0.98F, 0.7F); // 1.12 EntityMinecart setSize
        LIFT = NGTRegHandler.register(jp.ngt.rtm.entity.vehicle.EntityLift.class, jp.ngt.rtm.entity.vehicle.EntityLift::new, "lift", "RTM.E.Lift", getNextId(), 160, FREQ_VEHICLE, true, RTMCore.MODID, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE, jp.ngt.rtm.entity.vehicle.EntityVehicle.DEFAULT_SIZE);

        ELECTRIC_CAR = registerTrain(EntityTrainElectricCar.class, EntityTrainElectricCar::new, "electric_car", "RTM.E.ElectricCar");
        DIESEL_CAR = registerTrain(EntityTrainDieselCar.class, EntityTrainDieselCar::new, "diesel_car", "RTM.E.DieselCar");
        TEST_CAR = registerTrain(EntityTrainTest.class, EntityTrainTest::new, "test_car", "RTM.E.TrainTest");
        FREIGHT_CAR = registerTrain(EntityFreightCar.class, EntityFreightCar::new, "freight_car", "RTM.E.FreightCar");
        TANKER = registerTrain(EntityTanker.class, EntityTanker::new, "tanker", "RTM.E.Tanker");
    }

    private static <T extends EntityTrainBase> EntityType<T> registerTrain(Class<T> clazz, EntityType.EntityFactory<T> factory, String regName, String name) {
        return NGTRegHandler.register(clazz, factory, regName, name, getNextId(), RANGE, FREQ_VEHICLE, false, RTMCore.MODID, EntityTrainBase.TRAIN_WIDTH, EntityTrainBase.TRAIN_HEIGHT);
    }

    /** the registered type of an RTM entity class (1.12 entities were created from the class alone) */
    public static <T extends Entity> EntityType<T> type(Class<T> clazz) {
        return NGTRegHandler.getEntityType(clazz);
    }

    public static int getNextId() {
        return nextId++;
    }
}
