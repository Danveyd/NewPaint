package org.catrobat.paintroid.command.serialization

import android.graphics.Paint
import android.graphics.PointF
import com.esotericsoftware.kryo.Kryo
import com.esotericsoftware.kryo.io.Input
import com.esotericsoftware.kryo.io.Output
import org.catrobat.paintroid.command.implementation.BlurPathCommand

class BlurPathCommandSerializer(version: Int) : VersionSerializer<BlurPathCommand>(version) {
    override fun write(kryo: Kryo, output: Output, command: BlurPathCommand) {
        with(output) {
            writeInt(command.pointPath.size)
            command.pointPath.forEach { kryo.writeObject(output, it) }
            writeFloat(command.brushSize)
            writeInt(command.strength)
            writeInt(command.strokeCap.ordinal)
        }
    }

    override fun read(kryo: Kryo, input: Input, type: Class<out BlurPathCommand>): BlurPathCommand =
        super.handleVersions(this, kryo, input, type)

    override fun readCurrentVersion(kryo: Kryo, input: Input, type: Class<out BlurPathCommand>): BlurPathCommand {
        val pointPath = mutableListOf<PointF>()
        val size = input.readInt()
        repeat(size) { pointPath.add(kryo.readObject(input, PointF::class.java)) }
        val brushSize = input.readFloat()
        val strength = input.readInt()
        val cap = Paint.Cap.values()[input.readInt()]
        return BlurPathCommand(pointPath, brushSize, strength, cap)
    }
}
