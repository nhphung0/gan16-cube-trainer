package vn.cubeflow

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

enum class Method(val vi: String,val en: String=vi,val path: String) {
    BASIC("Cơ bản","Beginner", "LBL → 2-OLL → 2-PLL"),
    TWO("CFOP 2-Look",path="Cross → F2L → 2-OLL → 2-PLL"),
    MIXED("CFOP kết hợp Full PLL","CFOP + Full PLL","Cross → F2L → 2-OLL → PLL"),
    FULL("Full CFOP",path="Cross → F2L → OLL → PLL"),
    ROUX("Roux",path="FB → SB → 2-CMLL → LSE");
    fun title(vietnamese: Boolean)=if(vietnamese) vi else en
}
data class LessonStep(val title: String,val observation: String,val reason: String,
    val turns: List<Move>,val start: CubeState,val finish: CubeState,val caseId: String?=null,
    val standard: List<Move> = turns)
private data class Match(val a: Algorithm,val turns: List<Move>)
private val cornersU=listOf("UFR","UFL","UBL","UBR")
private val edgesU=listOf("UF","UR","UB","UL")
private val slots=listOf("FR","RB","BL","LF")
private fun CubeState.oriented(names: List<String>)=names.all { locate(it)/9==0 }
private fun CubeState.aligned(names: List<String>)=names.all { fixed(it) }
private fun CubeState.pattern()=(0..2).joinToString(" / ") { row ->
    (0..2).joinToString("") { col -> if(faces[3*row+col]=='U') "●" else "·" }
}
private fun CubeState.rows()="FRBL".map { f ->
    val i=FACES.indexOf(f)*9
    "$f  ${faces.substring(i,i+3)}"
}.joinToString("   ")

// Generate the recognition keys directly from the same catalog used in the drills.
class LessonCatalog(val library: List<Algorithm>) {
    internal val algorithms=library.associate { it.id to moves(it.moves) }
    internal val outer=algorithms.mapValues { outerTurns(it.value) }
    private val cases=slots.mapIndexed { n,slot ->
        val pair=listOf("D$slot",slot)
        buildMap<Long,Match> {
            for(u in upTurns) for(a in library.filter { it.category=="F2L" }) {
                val seq=u+outer.getValue(a.id).around(n)
                val key=CubeState().apply(seq.inverse()).track(pair)
                if(key !in this) put(key,Match(a,seq))
            }
        }
    }
    suspend fun plan(start: CubeState,method: Method,vi: Boolean=true,physical: Boolean=false): List<LessonStep> {
        val steps=mutableListOf<LessonStep>()
        var cube=start.centered()
        val locked=mutableListOf<String>()
        fun text(v: String,e: String)=if(vi) v else e
        fun add(title: String,see: String,why: String,seq: List<Move>,id: String?=null,standard: List<Move> = seq) {
            if(seq.isEmpty()) return
            val before=cube
            cube=before.apply(seq)
            check(cube.aligned(locked)) { "Lost a solved piece during $title" }
            steps+=LessonStep(title,see,why,seq,before,cube,id,standard)
        }
        suspend fun place(names: List<String>,actions: List<ActionMap>,title: String,why: String) {
            if(!cube.aligned(names)) {
                val target=CubeState().track(names)
                val seq=search(cube.track(names),actions.protect(locked)) { it==target }
                val spot=names.joinToString("   ") { cube.describe(it) }
                add(title,spot,why,seq)
                check(cube.aligned(names))
            }
            locked+=names
        }
        suspend fun pair(n: Int) {
            val slot=slots[n]
            val names=listOf("D$slot",slot)
            if(!cube.aligned(names)) {
                val table=cases[n]
                val actions=Tools3x3.corner.protect(locked)
                val goal=CubeState().track(names)
                val getOut=search(cube.track(names),actions) { it==goal || it in table }
                if(getOut.isNotEmpty()) add(text("F2L · Mở khe $slot","F2L · Free $slot"),
                    names.joinToString("   ") { cube.describe(it) },
                    text("Đưa viên bị kẹt ra tầng U. Đóng lại mặt vừa mở để giữ dấu cộng và các cặp đã ghép.",
                        "Lift the trapped piece to U. Close the face to restore the cross and finished pairs."),getOut)
                if(!cube.aligned(names)) {
                    val match=table.getValue(cube.track(names))
                    val d=if(cube.locate(names[0])/9==0) text("D hướng lên","D faces up")
                        else text("D hướng ngang","D faces sideways")
                    add("${match.a.name}  ·  $slot",names.joinToString("   ") { cube.describe(it) },
                        text("$d. Ghép góc D$slot với cạnh $slot rồi đưa cả cặp vào giữa hai tâm ${slot[0]} và ${slot[1]}. Dấu cộng phải giữ nguyên.",
                            "$d. Pair D$slot with $slot and insert between centers ${slot[0]} and ${slot[1]}. Keep the cross intact."),
                        match.turns,match.a.id)
                }
            }
            check(cube.aligned(names))
            locked+=names
        }
        val roux=method==Method.ROUX
        if(roux) {
            for(side in "LR") {
                val block=if(side=='L') text("Khối trái","Left block") else text("Khối phải","Right block")
                place(listOf("D$side"),Tools3x3.block,"$block · D$side",
                    text("Đưa cạnh D$side về dưới tâm $side để làm mốc cho hai cặp. Chừa lớp giữa để xoay tự do.",
                        "Place D$side below the $side center as an anchor for two pairs. Keep the middle slice free."))
                for(f in "FB") {
                    val edge="$f$side"
                    place(listOf("D$edge",edge),Tools3x3.block,"$block · $edge",
                        text("Nối góc D$edge với cạnh $edge sát cạnh D$side. Hai cặp và cạnh đáy tạo thành khối 1×2×3 ở mặt $side.",
                            "Join D$edge and $edge beside D$side. Two pairs and the lower edge form a 1×2×3 block on $side."))
                }
            }
        } else {
            for(f in "FRBL") {
                val piece="D$f"
                place(listOf(piece),Tools3x3.outer,text("Dấu cộng · $piece","Cross · $piece"),
                    text("Đưa nhãn D xuống đáy và khớp nhãn $f với tâm $f. Nếu chỉ khớp mặt D, các góc tầng đầu sẽ lệch màu bên.",
                        "Turn the D sticker down and line up $f with its center. Matching only D would leave the first layer misaligned."))
            }
            if(method==Method.BASIC) {
                for(slot in slots) place(listOf("D$slot"),Tools3x3.corner,
                    text("Góc tầng 1 · D$slot","First layer · D$slot"),
                    text("Tìm góc có ba màu D, ${slot[0]}, ${slot[1]}. Đặt góc vào giao điểm ba tâm, giữ dấu cộng sau chuỗi xoay.",
                        "Place the D, ${slot[0]}, ${slot[1]} corner where its three centers meet. Restore the cross at the end."))
                for(slot in slots) place(listOf(slot),Tools3x3.middle,
                    text("Cạnh tầng 2 · $slot","Middle edge · $slot"),
                    text("Đưa cạnh $slot vào giữa tâm ${slot[0]} và ${slot[1]}. Chuỗi xoay tạm mở một góc để chèn cạnh rồi trả góc về.",
                        "Insert $slot between ${slot[0]} and ${slot[1]}. Open a corner to make room for the edge, then restore the corner."))
            } else for(n in slots.indices) pair(n)
        }
        val fullOLL=method==Method.FULL
        val fullPLL=fullOLL || method==Method.MIXED
        suspend fun last(title: String,category: String,ids: IntRange,why: String,post: Boolean,
                         success: (CubeState)->Boolean) {
            if(success(cube)) return
            var chosen: Match?=null
            for(u in upTurns) {
                coroutineContext.ensureActive()
                val aligned=cube.apply(u)
                for(i in ids) {
                    val id="$category-$i"
                    val seq=outer.getValue(id)
                    val candidate=aligned.apply(seq)
                    val end=(if(post) upTurns else listOf(emptyList())).firstOrNull { success(candidate.apply(it)) } ?: continue
                    val route=u+seq+end
                    if(chosen==null || route.size<chosen.turns.size) chosen=Match(library.first { it.id==id },route)
                }
            }
            val match=checkNotNull(chosen) { "Case missing for $title ${cube.faces}" }
            val see=if(post) cube.rows() else text("Mặt U","U face")+"   "+cube.pattern()+"\n"+cube.rows()
            val name=if(roux) match.a.name.substringAfter(' ') else match.a.name
            add("$title · $name",see,why,match.turns,match.a.id)
        }
        if(!roux && !fullOLL) {
            val lit=edgesU.count { cube.locate(it)/9==0 }
            last(text("Dấu cộng U","U cross"),"2-OLL",1..3,
                text("Đã có $lit/4 cạnh hướng lên. Lật các cạnh còn thiếu để tạo dấu cộng trên U, chưa cần khớp màu bên.",
                    "$lit/4 edges face up. Orient the other edges to make the U cross. Side colors can wait."),false) { it.oriented(edgesU) }
        }
        if(fullOLL) last("Full OLL","OLL",1..57,
            text("So hình các ô U và các nhãn U ở sườn. Định hướng cả tám viên trong một lần để chỉ còn hoán vị.",
                "Match U stickers on top and sides. Orient all eight pieces together, leaving only permutation."),false) {
            it.oriented(edgesU+cornersU)
        } else last(if(roux) "CMLL 1" else text("Hướng góc U","Orient corners"),"2-OLL",4..10,
            if(roux) text("Chỉ nhìn bốn góc U. Lật nhãn U lên trên, giữ hai khối. Sáu cạnh sẽ được xử lý ở LSE.",
                "Orient the four U corners while keeping both blocks. Leave the six edges for LSE.")
            else text("Xoay hướng bốn góc để hoàn thành màu mặt U. Chuỗi này giữ hướng bốn cạnh của dấu cộng.",
                "Orient the corners to finish the U face without losing the four oriented edges."),false) { it.oriented(cornersU) }
        fun align(cornersOnly: Boolean) {
            val u=upTurns.firstOrNull { seq -> val c=cube.apply(seq)
                if(cornersOnly) c.aligned(cornersU) else c.isSolved() } ?: return
            add(text("Căn tầng trên","Align U"),cube.rows(),
                text("Các góc đã đúng thứ tự. Xoay U để các màu ở góc trùng với tâm bên tương ứng.",
                    "The corners are in order. Turn U to align their side stickers with the centers."),u)
        }
        align(!fullPLL)
        if(!fullPLL) {
            last(if(roux) "CMLL 2" else text("Đổi góc U","Permute corners"),"2-PLL",1..2,
                text("So hai góc ở đầu mỗi hàng. Đổi đúng vị trí các góc trước để các cạnh còn lại có mốc căn màu.",
                    "Compare the ends of each row. Permute corners first to create reference points for the edges."),true) { it.aligned(cornersU) }
        }
        if(roux) {
            val t=Tools3x3
            fun lse(title: String,seq: List<Move>,why: String) {
                val see=listOf("UL","UR","UF","UB","DF","DB").joinToString("  ") { k ->
                    val pos=cube.locate(k)
                    "$k→${FACES[pos/9]}"
                }
                add("LSE · $title",see,why,if(physical) outerTurns(seq) else seq,standard=seq)
            }
            val eo=search(cube.track(t.lsePieces),t.mu,t::oriented)
            lse("EO",eo,text("Đưa nhãn U hoặc D của sáu cạnh về mặt trên hoặc dưới. M là lớp giữa, cùng chiều với L.",
                "Bring U or D stickers of all six edges to the top or bottom. M turns the middle slice like L."))
            val lr=search(cube.track(t.lsePieces),t.mu,t::laterals)
            lse("UL + UR",lr,text("Đặt cạnh UL và UR giữa các góc cùng màu. Hai mặt bên sẽ hoàn tất và chỉ còn bốn cạnh giữa.",
                "Place UL and UR between matching corners. This completes both sides and leaves four middle edges."))
            val root=cube.track(t.lsePieces)
            val first=search(root,t.mu) { it in t.tails }
            val tail=t.tails.getValue(cube.apply(first).track(t.lsePieces))
            lse("4c",first+tail,text("Đổi các cạnh còn lại trong lớp giữa. Trả tâm U về trên và khớp cả sáu mặt.",
                "Cycle the remaining middle edges. Restore the U center and line up all six faces."))
        } else {
            last(if(fullPLL) "Full PLL" else text("Đổi cạnh U","Permute edges"),
                if(fullPLL) "PLL" else "2-PLL",if(fullPLL) 1..21 else 3..6,
                if(fullPLL) text("Đọc các hàng bên theo thứ tự F R B L. Đổi đồng thời các viên sai vị trí và căn U để khớp tâm.",
                    "Read the side rows in F R B L order. Permute misplaced pieces together and align U to the centers.")
                else text("Góc đã khớp tâm. Đổi chỗ các cạnh theo màu tâm đích mà không làm lệch góc.",
                    "The corners match their centers. Cycle edges to their matching centers without disturbing the corners."),true) { it.isSolved() }
        }
        check(cube.isSolved())
        return steps
    }
}
