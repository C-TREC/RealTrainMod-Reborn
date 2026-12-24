/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.ResourceLocation
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO

/**
 * fixRTM's generated images (dummy model button textures) under fix-rtm:.
 * 1.12 served them from a virtual resource pack; 1.20.4 registers them as dynamic textures with the texture
 * manager (render thread) - same locations, same images. Client only.
 */
object GeneratedResourcePack {
    private const val DOMEIN = "fix-rtm"
    private val nextId = AtomicInteger(1)

    fun addImage(img: BufferedImage): ResourceLocation = addImage("generated/%08x.png".format(nextId.getAndIncrement()), img)

    fun addImage(name: String, img: BufferedImage): ResourceLocation {
        val location = ResourceLocation(DOMEIN, name)
        val png = ByteArrayOutputStream().also { ImageIO.write(img, "PNG", it) }.toByteArray()
        RenderSystem.recordRenderCall {
            Minecraft.getInstance().textureManager.register(location, DynamicTexture(NativeImage.read(png)))
        }
        return location
    }

    // ---- 1.12 GeneratedResourcePack.addImageGenerator / addFileGenerator (files of the virtual resource pack) ----

    /** path in the fix-rtm domain ("textures/...") -> generator(reader of other resources) */
    private val fileGenerators = java.util.concurrent.ConcurrentHashMap<String, (Reader) -> ByteArray>()
    private val generated = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    /** reads a resource of the client resources (here: the add-on pack bridge passes its own lookup) */
    fun interface Reader {
        fun read(location: ResourceLocation): java.io.InputStream?
    }

    fun addImageGenerator(path: String, generator: (Reader) -> BufferedImage) {
        fileGenerators[path] = { reader -> ByteArrayOutputStream().also { ImageIO.write(generator(reader), "PNG", it) }.toByteArray() }
    }

    fun addFileGenerator(path: String, generator: (Reader) -> ByteArray) {
        fileGenerators[path] = generator
    }

    /**
     * the generated file at [path] of the fix-rtm domain, or null. Called by
     * tw.com.c_trec.rtmr.compat.pack.RTMPackResources; computed once and kept (1.12: once per resource reload).
     */
    @JvmStatic
    fun getGeneratedFile(namespace: String, path: String, reader: Reader): ByteArray? {
        if (namespace != DOMEIN) return null
        val generator = fileGenerators[path] ?: return null
        generated[path]?.let { return it }
        val bytes = try {
            generator(reader)
        } catch (e: Throwable) {
            com.anatawa12.fixRtm.Loggers.getLogger("GeneratedResourcePack").error("generating fix-rtm:$path", e)
            return null
        }
        generated[path] = bytes
        return bytes
    }

    private const val TEST_TRAIN_TEXTURE = "textures/generated/items/item_test_train.png"

    /**
     * 1.12 FixRtm.registerGenerators: the test train item texture, with "TEST" written over item_ec if enabled.
     * Called again when the option changes: the picture generated for the old value is dropped, and the next
     * resource reload gets the new one.
     */
    fun registerTestTrainTexture() {
        generated.remove(TEST_TRAIN_TEXTURE)
        if (com.anatawa12.fixRtm.asm.config.MainConfig.changeTestTrainTextureEnabled) {
            addImageGenerator(TEST_TRAIN_TEXTURE) { reader ->
                val baseBackImage = reader.read(ResourceLocation("rtm", "textures/items/item_ec.png"))!!.use { ImageIO.read(it) }
                val testTrainText = reader.read(ResourceLocation(DOMEIN, "textures/template/test_train_text.png"))!!.use { ImageIO.read(it) }
                val img = BufferedImage(
                    kotlin.math.max(baseBackImage.width, testTrainText.width),
                    kotlin.math.max(baseBackImage.height, testTrainText.height),
                    BufferedImage.TYPE_INT_ARGB)

                val graphics = img.createGraphics()

                graphics.drawImage(baseBackImage, 0, 0, img.width, img.height, java.awt.Color(0, 0, 0, 0), null)
                graphics.drawImage(testTrainText, 0, 0, img.width, img.height, java.awt.Color(0, 0, 0, 0), null)

                img
            }
        } else {
            addFileGenerator(TEST_TRAIN_TEXTURE) { reader ->
                reader.read(ResourceLocation("rtm", "textures/items/item_ec.png"))!!.use { it.readBytes() }
            }
        }
    }
}
