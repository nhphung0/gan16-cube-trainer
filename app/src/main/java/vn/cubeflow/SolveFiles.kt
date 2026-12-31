package vn.cubeflow

import java.io.InputStream
import kotlinx.serialization.encodeToString

object SolveFiles {
    private const val LIMIT=16*1024*1024
    private const val HEADER="date,scramble,duration,penalty,turns,gyro,target"
    fun export(rows: List<Solve>,csv: Boolean): String {
        if(!csv) return json.encodeToString(rows)
        return buildString {
            append(HEADER).append("\r\n")
            for(row in rows) {
                val fields=listOf(row.date,row.scramble,row.duration,row.penalty,row.turns,row.gyro,row.target)
                append(fields.joinToString(",") { field ->
                    "\""+field.toString().replace("\"","\"\"")+"\""
                }).append("\r\n")
            }
        }
    }

    private fun columns(line: String): List<String> {
        val fields=mutableListOf<String>()
        val current=StringBuilder()
        var quoted=false
        var i=0
        while(i<line.length) {
            val ch=line[i++]
            when {
                ch=='"' && quoted && line.getOrNull(i)=='"' -> { current.append('"'); i++ }
                ch=='"' -> quoted=!quoted
                ch==',' && !quoted -> { fields+=current.toString(); current.clear() }
                else -> current.append(ch)
            }
        }
        require(!quoted && fields.size==6)
        return fields+current.toString()
    }
    fun read(input: InputStream): List<Solve> {
        val text=input.bufferedReader().use { reader ->
            val buf=CharArray(8192)
            buildString {
                while(true) {
                    val n=reader.read(buf)
                    if(n<0) break
                    require(length+n<=LIMIT)
                    append(buf,0,n)
                }
            }
        }.removePrefix("\uFEFF").trim()
        val rows=if(text.startsWith("[")) json.decodeFromString<List<Solve>>(text) else {
            require(text.lineSequence().first()==HEADER)
            text.lineSequence().drop(1).filter(String::isNotBlank).map { line ->
                val f=columns(line)
                Solve(0,f[0].toLong(),f[1],f[2].toLong(),f[3].toInt(),f[4],f[5],f[6])
            }.toList()
        }
        require(rows.size<=50000)
        return rows.map { row ->
            require(row.date>=0 && row.duration in 0..604800000L && row.penalty in setOf(-1,0,2))
            Target.valueOf(row.target)
            val sequence=moves(row.scramble)
            require(sequence.size in 1..1000 && sequence.all { it.face in FACES })
            val turns=json.decodeFromString<List<TimedMove>>(row.turns)
            require(turns.size in 1..50000 && turns.all { it.stamp>=0 && it.move.toString()==it.notation })
            require(turns.zipWithNext().all { (a,b) -> b.stamp>=a.stamp })
            require(turns.last().stamp-turns.first().stamp==row.duration)
            val samples=json.decodeFromString<List<Sample>>(row.gyro)
            require(samples.all { it.at>=0 } && samples.zipWithNext().all { (a,b) -> b.at>=a.at })
            row.copy(id=0,scramble=sequence.joinToString(" "),turns=json.encodeToString(turns),gyro=json.encodeToString(samples))
        }
    }
    fun newRows(rows: List<Solve>,existing: List<Solve>): List<Solve> {
        val seen=existing.mapTo(hashSetOf()) { Triple(it.date,it.target,it.scramble) }
        return rows.filter { seen.add(Triple(it.date,it.target,it.scramble)) }
    }
}
