/*
 * Minecraft Forge
 * Copyright (c) 2016-2018.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation version 2.1
 * of the License.
 */

package tw.com.c_trec.rtmr.fixrtm.utils

/**
 * port: Forge 1.12 `net.minecraftforge.common.util.TextTable` (LGPL 2.1), the subset fixRTM's crash report uses,
 * producing the same text.
 */
class TextTable(private val columns: List<Column>) {
    private val rows = ArrayList<List<String>>()

    fun append(destination: StringBuilder, lineEnding: String) {
        printRow(destination, columns.map { it.formatHeader(" ") })
        destination.append(lineEnding)
        printSeparators(destination)
        for (row in rows) {
            destination.append(lineEnding)
            printRow(destination, row.mapIndexed { i, v -> columns[i].format(v, " ") })
        }
    }

    private fun printSeparators(destination: StringBuilder) {
        destination.append('|')
        for (column in columns) {
            destination.append(if (column.alignment != Alignment.RIGHT) ':' else ' ')
            destination.append(column.getSeparator('-'))
            destination.append(if (column.alignment != Alignment.LEFT) ':' else ' ')
            destination.append('|')
        }
    }

    private fun printRow(destination: StringBuilder, values: List<String>) {
        destination.append('|')
        for (value in values) {
            destination.append(' ')
            destination.append(value)
            destination.append(' ')
            destination.append('|')
        }
    }

    fun add(vararg values: Any?) {
        if (values.size != columns.size) {
            throw IllegalArgumentException("Received wrong amount of values for table row, expected " + columns.size + ", received " + columns.size + ".")
        }
        val row = ArrayList<String>(values.size)
        for (i in values.indices) {
            val value = values[i].toString()
            row.add(value)
            columns[i].fit(value)
        }
        rows.add(row)
    }

    class Column(private val header: String, val alignment: Alignment = Alignment.LEFT) {
        private var width = header.length

        fun formatHeader(padding: String) = format(header, padding)

        fun format(value: String, padding: String): String = when (alignment) {
            Alignment.LEFT -> value.padEnd(width, padding[0])
            Alignment.RIGHT -> value.padStart(width, padding[0])
            Alignment.CENTER -> {
                val left = (width - value.length) / 2
                value.padStart(left + value.length, padding[0]).padEnd(width, padding[0])
            }
        }

        fun getSeparator(character: Char) = "".padStart(width, character)

        fun fit(value: String) {
            if (value.length > width) width = value.length
        }
    }

    enum class Alignment { LEFT, CENTER, RIGHT }

    companion object {
        @JvmStatic
        fun column(header: String) = Column(header)

        @JvmStatic
        fun column(header: String, alignment: Alignment) = Column(header, alignment)
    }
}
