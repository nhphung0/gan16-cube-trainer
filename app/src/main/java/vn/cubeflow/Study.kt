package vn.cubeflow

import kotlinx.serialization.Serializable

@Serializable
data class Study(
    val cross: Int=2, val base: Char='U', val intuitiveCorners: Boolean=true,
    val intuitivePairs: Boolean=false, val oll: Int=0, val pll: Int=0,
    val fullCmll: Boolean=false, val gyroLse: Boolean=false, val stage: String="ALL"
)

class NoShortPath: Exception()
fun Method.stages(): List<String> = when(this) {
    Method.BASIC -> listOf("CROSS","CORNERS","MIDDLE","OLL","PLL")
    Method.ROUX -> listOf("FB","SB","CMLL","LSE")
    else -> listOf("CROSS","F2L","OLL","PLL")
}
fun Method.categories(p: Study): Set<String> {
    if(this==Method.ROUX) return when(p.stage) {
        "CMLL" -> setOf(if(p.fullCmll) "CMLL" else "2-CMLL")
        "LSE" -> setOf("LSE")
        "FB","SB" -> setOf("BLOCK")
        else -> setOf("BLOCK",if(p.fullCmll) "CMLL" else "2-CMLL","LSE")
    }
    return buildSet {
        if(this@categories==Method.BASIC || p.stage=="CROSS") add("LBL")
        if(this@categories!=Method.BASIC && p.stage in listOf("ALL","F2L")) add("F2L")
        if(p.stage in listOf("ALL","OLL") && (this@categories!=Method.BASIC || p.oll!=0 || p.stage=="OLL"))
            add(if(p.oll==2 || p.oll==0 && this@categories==Method.FULL) "OLL" else "2-OLL")
        if(p.stage in listOf("ALL","PLL") && (this@categories!=Method.BASIC || p.pll!=0 || p.stage=="PLL"))
            add(if(p.pll==2 || p.pll==0 && this@categories in listOf(Method.FULL,Method.MIXED)) "PLL" else "2-PLL")
    }
}
fun List<Algorithm>.filtered(method: Method,p: Study): List<Algorithm> {
    val cats=method.categories(p)
    return filter { a -> a.category in cats && when(a.category) {
        "LBL" -> when(p.stage) {
            "ALL" -> !(p.oll!=0 && a.id in listOf("LBL-4","LBL-5") || p.pll!=0 && a.id in listOf("LBL-6","LBL-7"))
            "CROSS" -> a.id=="LBL-1"
            "CORNERS" -> a.id=="LBL-2"
            "MIDDLE" -> a.id=="LBL-3"
            else -> false
        }
        "BLOCK" -> p.stage=="ALL" || a.name.startsWith(p.stage)
        else -> true
    } }
}
// The inverse of the outer-turn solution preserves the selected six centers.
internal fun Algorithm.setup()=outerTurns(moves(moves)).inverse()
internal fun Algorithm.preview(grip: Grip)=grip.centers.apply(setup())

fun Algorithm.maskPieces(start: CubeState=CubeState()): Set<String> {
    val corners=listOf("UFR","UFL","UBL","UBR")
    val upper=corners+listOf("UF","UB","UL","UR")
    val pieces=when(category) {
        "F2L" -> listOf("DFR","FR")
        "2-CMLL","CMLL" -> corners
        "BLOCK" -> if(name.startsWith("FB")) firstBlock else secondBlock
        "LSE" -> Tools3x3.lsePieces.take(6)
        "LBL" -> when(id) {
            "LBL-1" -> crossPieces
            "LBL-2" -> listOf("DFR")
            "LBL-3" -> listOf("FR")
            else -> upper
        }
        else -> upper
    }
    return pieces.map { name ->
        name.map { start.faces[FACES.indexOf(it)*9+4] }.sorted().joinToString("")
    }.toSet()
}
