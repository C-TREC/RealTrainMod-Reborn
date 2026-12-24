/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.ngtlib.renderer.model

import com.anatawa12.fixRtm.caching.ModelPackBasedCache
import com.anatawa12.fixRtm.caching.TaggedFileManager
import com.anatawa12.fixRtm.fixCacheDir
import com.anatawa12.fixRtm.io.FIXModelPack
import com.anatawa12.fixRtm.readUTFNullable
import com.anatawa12.fixRtm.utils.DigestUtils
import com.anatawa12.fixRtm.writeUTFNullable
import io.netty.buffer.ByteBuf
import io.netty.buffer.ByteBufInputStream
import io.netty.buffer.Unpooled
import jp.ngt.ngtlib.io.FileType
import jp.ngt.ngtlib.renderer.model.*
import tw.com.c_trec.rtmr.ngtlib.renderer.model.*
import jp.ngt.ngtlib.io.ResourceLocationCustom
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.minecraft.resources.ResourceLocation
import java.io.*

@Environment(EnvType.CLIENT)
object CachedPolygonModel {
    private val cache = ModelPackBasedCache(
        fixCacheDir.resolve("polygon-model"),
        // 0x0000 = the 1.12 format (a file in it, e.g. from a 1.12 instance, is replaced on first use);
        //  0x0001 = the same data with shared Vertex / TextureCoordinate objects written once and referenced by index
        0x0000 to LegacySerializer,
        0x0001 to Serializer,
    )

    val type = FileType("fixrtm-cached-polygon-model-file", "fixrtm cached polygon model file.")

    fun getCachedModel(pack: FIXModelPack, resource: ResourceLocation, accuracy: VecAccuracy): PolygonModel? {
        val sha1 = DigestUtils.sha1Hex("cached-model:$accuracy:$resource")
        return cache.get(pack, sha1, Serializer)
    }

    fun putCachedModel(pack: FIXModelPack, resource: ResourceLocation, accuracy: VecAccuracy, model: PolygonModel) {
        val sha1 = DigestUtils.sha1Hex("cached-model:$accuracy:$resource")
        cache.put(pack, sha1, model)
    }

    private object Serializer : TaggedFileManager.Serializer<PolygonModel> {
        override val type: Class<PolygonModel> get() = PolygonModel::class.java

        override fun serialize(stream: OutputStream, value: PolygonModel) {
            IndexedModelWriter.write(DataOutputStream(stream), value)
        }

        override fun deserialize(stream: InputStream): PolygonModel {
            return CachedModel(stream, true)
        }
    }

    /** 1.12 format (tag 0): never written (its type is no model class); reading one makes it a cache miss */
    private object LegacySerializer : TaggedFileManager.Serializer<Any> {
        // only used to pick a serializer for writing: no model is a LegacyFormat
        @Suppress("UNCHECKED_CAST")
        override val type: Class<Any> get() = LegacyFormat::class.java as Class<Any>

        override fun serialize(stream: OutputStream, value: Any) {
            throw IOException("the 1.12 cache format is not written")
        }

        // a 1.12-format file is dropped (FileCache deletes a file whose reading throws an IOException) and the model
        //  is parsed and cached again in the shared format
        override fun deserialize(stream: InputStream): Any = throw IOException("1.12 cache format: cached again")
    }

    private class LegacyFormat private constructor()

    /**
     * public (private in 1.12) so ModelPackManager can pack its geometry like an MqoModel (PackedGeometry).
     * [indexed] = format 0x0001: the Vertex / TextureCoordinate objects the original model shared
     * (an MQO vertex used by several faces, a face normal used by every corner of a flat face) are shared again, as
     * in the parsed model. The 1.12 format created one object per face corner, which costs much more heap than the
     * parsed model. Same values: a vertex is restored to the stored value it had when the file was written. The
     * geometry is in arrays already where PackedGeometry would put it there (IndexedGeometry).
     */
    class CachedModel(file: InputStream, indexed: Boolean) : PolygonModel() {
        private val materials = mutableMapOf<String, Material>()

        init {
            // the whole file at once: a model is millions of values, and a stream reads each of them byte by byte
            val buffer = Unpooled.wrappedBuffer(file.readAllBytes())
            val reader = ByteBufInputStream(buffer) as DataInput
            drawMode = reader.readInt()
            accuracy = readVecAccuracy(reader)
            readSizeBox(reader)
            if (indexed) {
                readIndexed(reader, buffer)
            } else {
                repeat(reader.readInt()) {
                    groupObjects.add(readGroupObject(reader))
                }
            }
            repeat(reader.readInt()) {
                materials[reader.readUTF()] = readMaterial(reader)
            }
        }

        // the tables and the faces go to IndexedGeometry as they are stored, which gives the groups their geometry
        //  without a Vertex / TextureCoordinate / Face object per stored value
        private fun readIndexed(reader: DataInput, buffer: ByteBuf) {
            val vertices = readTable(buffer, reader.readInt() * 3) { Vertex.restoredRaw(it, accuracy) }
            val texCoords = readTable(buffer, reader.readInt() * 2) { TextureCoordinate.createdRaw(it, accuracy) }
            val geometry = IndexedGeometry(accuracy, vertices, texCoords)
            repeat(reader.readInt()) {
                val obj = GroupObject(reader.readUTF(), reader.readByte().toInt())
                obj.smoothingAngle = reader.readFloat()
                val faces = reader.readInt()
                geometry.beginGroup(obj, faces)
                repeat(faces) {
                    val material = reader.readByte()
                    val size = reader.readInt()
                    val hasNormals = reader.readBoolean()
                    geometry.beginFace(material, hasNormals)
                    repeat(size) {
                        val vertex = reader.readInt()
                        val texCoord = reader.readInt()
                        geometry.corner(vertex, texCoord, if (hasNormals) reader.readInt() else -1)
                    }
                    geometry.endFace(reader.readInt())
                }
                groupObjects.add(obj)
            }
            geometry.finish()
        }

        /**
         * the next [count] floats of [buffer], which [reader] reads from, each as the field [raw] makes of it. In
         * one piece: the tables are most of the file.
         */
        private inline fun readTable(buffer: ByteBuf, count: Int, raw: (Float) -> Int): IntArray {
            if (buffer.readableBytes() / 4 < count) throw EOFException()
            val floats = FloatArray(count)
            buffer.nioBuffer(buffer.readerIndex(), count * 4).asFloatBuffer().get(floats)
            buffer.skipBytes(count * 4)
            return IntArray(count) { raw(floats[it]) }
        }

        private fun readVecAccuracy(reader: DataInput) = when (val value = reader.readUnsignedByte()) {
            0 -> VecAccuracy.LOW
            1 -> VecAccuracy.MEDIUM
            else -> error("invalid VecAccuracy: $value")
        }

        private fun readSizeBox(reader: DataInput) {
            sizeBox[0] = reader.readFloat()
            sizeBox[1] = reader.readFloat()
            sizeBox[2] = reader.readFloat()
            sizeBox[3] = reader.readFloat()
            sizeBox[4] = reader.readFloat()
            sizeBox[5] = reader.readFloat()
        }

        private fun readGroupObject(reader: DataInput): GroupObject {
            val obj = GroupObject(reader.readUTF(), reader.readByte().toInt())
            obj.smoothingAngle = reader.readFloat()
            repeat(reader.readInt()) {
                obj.faces.add(readFace(reader))
            }
            return obj
        }

        private fun readFace(reader: DataInput): Face {
            val material = reader.readByte().toInt()
            val size = reader.readInt()
            val face = Face(size, material)
            face.vertexNormals = arrayOfNulls(size)
            repeat(size) { i ->
                face.vertices[i] = readVertex(reader)
                face.textureCoordinates[i] = readTextureCoordinate(reader)
                face.vertexNormals[i] = readVertex(reader)
            }
            face.faceNormal = readVertex(reader)

            return face
        }

        private fun readVertex(reader: DataInput): Vertex {
            return Vertex.restore(
                reader.readFloat(),
                reader.readFloat(),
                reader.readFloat(),
                accuracy
            )
        }

        private fun readTextureCoordinate(reader: DataInput): TextureCoordinate {
            return TextureCoordinate.create(
                reader.readFloat(),
                reader.readFloat(),
                accuracy
            )
        }

        private fun readMaterial(reader: DataInput): Material {
            // ResourceLocationCustom keeps 1.12 pack paths that the 1.20 constructor rejects
            return Material(reader.readByte(), reader.readUTFNullable()?.let { ResourceLocationCustom(it) })
        }

        override fun getMaterials(): Map<String, Material> = materials
        override fun getType(): FileType = CachedPolygonModel.type

        override fun parseLine(currentLine: String?, lineCount: Int) = TODO("Not yet implemented")
        override fun postInit() = TODO("Not yet implemented")
    }

    /**
     * format 0x0001. Header and materials as the 1.12 format; then the distinct Vertex objects (by
     * identity: positions and normals, in traversal order) and TextureCoordinate objects as tables, and the faces as
     * indices into them (-1 = null; 1.12 could not write a face without UVs / normals and left such a model uncached).
     */
    private object IndexedModelWriter {
        fun write(writer: DataOutputStream, value: PolygonModel) {
            val vIndex = java.util.IdentityHashMap<Vertex, Int>()
            val vList = ArrayList<Vertex>()
            val tIndex = java.util.IdentityHashMap<TextureCoordinate, Int>()
            val tList = ArrayList<TextureCoordinate>()
            fun v(x: Vertex?): Int = if (x == null) -1 else vIndex.getOrPut(x) { vList.add(x); vList.size - 1 }
            fun t(x: TextureCoordinate?): Int = if (x == null) -1 else tIndex.getOrPut(x) { tList.add(x); tList.size - 1 }
            // indices first (the tables are written before the faces)
            val faceData = ArrayList<IntArray>()
            for (group in value.groupObjects) {
                for (face in group.faces) {
                    val n = face.vertices.size
                    val normals = face.vertexNormals
                    val data = IntArray(n * 3 + 1)
                    for (i in 0 until n) {
                        data[i * 3] = v(face.vertices[i])
                        data[i * 3 + 1] = t(face.textureCoordinates[i])
                        data[i * 3 + 2] = if (normals == null) -1 else v(normals[i])
                    }
                    data[n * 3] = v(face.faceNormal)
                    faceData.add(data)
                }
            }

            writer.writeInt(value.drawMode)
            writer.writeByte(when (value.accuracy) {
                VecAccuracy.LOW -> 0
                VecAccuracy.MEDIUM -> 1
                else -> error("invalid VecAccuracy: ${value.accuracy}")
            })
            for (i in 0 until 6) writer.writeFloat(value.size[i])
            writer.writeInt(vList.size)
            for (x in vList) {
                writer.writeFloat(x.x)
                writer.writeFloat(x.y)
                writer.writeFloat(x.z)
            }
            writer.writeInt(tList.size)
            for (x in tList) {
                writer.writeFloat(x.u)
                writer.writeFloat(x.v)
            }
            writer.writeInt(value.groupObjects.size)
            var k = 0
            for (group in value.groupObjects) {
                writer.writeUTF(group.name)
                writer.writeByte(group.drawMode.toInt())
                writer.writeFloat(group.smoothingAngle)
                writer.writeInt(group.faces.size)
                for (face in group.faces) {
                    val data = faceData[k++]
                    val n = face.vertices.size
                    writer.writeByte(face.materialId.toInt())
                    writer.writeInt(n)
                    val hasNormals = face.vertexNormals != null
                    writer.writeBoolean(hasNormals)
                    for (i in 0 until n) {
                        writer.writeInt(data[i * 3])
                        writer.writeInt(data[i * 3 + 1])
                        if (hasNormals) writer.writeInt(data[i * 3 + 2])
                    }
                    writer.writeInt(data[n * 3])
                }
            }
            writer.writeInt(value.materials.size)
            for ((name, material) in value.materials) {
                writer.writeUTF(name)
                writer.writeByte(material.id.toInt())
                writer.writeUTFNullable(material.texture?.toString())
            }
            writer.flush()
        }
    }

    /** the 1.12 writer (format 0x0000), kept for reference; no longer used */
    @Suppress("unused")
    private object CachedModelWriter {

        fun writeCachedModel(writer: OutputStream, value: PolygonModel) {
            writeCachedModel(DataOutputStream(writer) as DataOutput, value)
        }

        fun writeCachedModel(writer: DataOutput, value: PolygonModel) {
            writer.writeInt(value.drawMode)
            writeVecAccuracy(writer, value.accuracy)
            writeSizeBox(writer, value.size)
            writer.writeInt(value.groupObjects.size)
            for (groupObject in value.groupObjects) {
                writeGroupObject(writer, groupObject)
            }
            writer.writeInt(value.materials.size)
            for ((name, material) in value.materials) {
                writer.writeUTF(name)
                writeMaterial(writer, material)
            }
        }


        @Suppress("REDUNDANT_ELSE_IN_WHEN")
        private fun writeVecAccuracy(writer: DataOutput, value: VecAccuracy) = when (value) {
            VecAccuracy.LOW -> writer.writeByte(0)
            VecAccuracy.MEDIUM -> writer.writeByte(1)
            else -> error("invalid VecAccuracy: $value")
        }

        private fun writeSizeBox(writer: DataOutput, value: FloatArray) {
            writer.writeFloat(value[0])
            writer.writeFloat(value[1])
            writer.writeFloat(value[2])
            writer.writeFloat(value[3])
            writer.writeFloat(value[4])
            writer.writeFloat(value[5])
        }

        private fun writeGroupObject(writer: DataOutput, value: GroupObject) {
            writer.writeUTF(value.name)
            writer.writeByte(value.drawMode.toInt())
            writer.writeFloat(value.smoothingAngle)
            writer.writeInt(value.faces.size)
            for (face in value.faces) {
                writeFace(writer, face)
            }
        }

        private fun writeFace(writer: DataOutput, value: Face) {
            writer.writeByte(value.materialId.toInt())
            writer.writeInt(value.vertices.size)
            for (i in value.vertices.indices) {
                writeVertex(writer, value.vertices[i])
                writeTextureCoordinate(writer, value.textureCoordinates[i])
                writeVertex(writer, value.vertexNormals[i])
            }

            writeVertex(writer, value.faceNormal)
        }

        private fun writeVertex(writer: DataOutput, value: Vertex) {
            writer.writeFloat(value.x)
            writer.writeFloat(value.y)
            writer.writeFloat(value.z)
        }

        private fun writeTextureCoordinate(writer: DataOutput, value: TextureCoordinate) {
            writer.writeFloat(value.u)
            writer.writeFloat(value.v)
        }

        private fun writeMaterial(writer: DataOutput, value: Material) {
            writer.writeByte(value.id.toInt())
            writer.writeUTFNullable(value.texture?.toString())
        }
    }

    fun load() {}
}
