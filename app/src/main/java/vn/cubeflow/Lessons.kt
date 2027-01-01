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
    val standard: List<Move> = turns,val stage: String="ALL",
    val pieces: List<String> = emptyList(),val focus: Set<String> = emptySet(),
    val previewFaces: String=start.faces)
private data class Match(val a: Algorithm,val turns: List<Move>)
private val cornersU=listOf("UFR","UFL","UBL","UBR")
private val edgesU=listOf("UF","UR","UB","UL")
private val slots=listOf("FR","RB","BL","LF")
private fun CubeState.oriented(names: List<String>)=names.all { locate(it)/9==0 }
private fun CubeState.aligned(names: List<String>)=names.all { fixed(it) }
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
    suspend fun plan(start: CubeState,method: Method,vi: Boolean=true,physical: Boolean=false,
                     study: Study=Study(base='D',intuitiveCorners=false),gyro: Boolean=false,
                     optimal: Boolean=false): List<LessonStep> {
        if(start.isSolved()) return emptyList()
        val target=study.base
        val rotations=listOf(emptyList(),moves("x"),moves("x'"),moves("x2"),moves("z"),moves("z'"))
        val top=method==Method.BASIC && study.cross==1
        val pre=if(target=='=') {
            if(top) moves("x2") else emptyList()
        } else if(target=='*') rotations.maxBy { r ->
            val cube=start.apply(r).centered()
            (if(method==Method.ROUX) firstBlock else crossPieces).count(cube::fixed)
        } else rotations.first { start.apply(it).faces[31]==target }
        val half=Move('x',2)
        val planned=solve(start.apply(pre).centered(),method,vi,physical && !(gyro && study.gyroLse),study,optimal)
        val result=mutableListOf<LessonStep>()
        var raw=start
        var reference=CubeState()
        val canRotate=!physical || gyro
        fun append(step: LessonStep) {
            var seq=step.turns
            if(!canRotate) {
                seq=buildList {
                    for(m in seq.flatMap { it.components() }) {
                        if(m.face in "xyz") reference=reference.turn(m)
                        else add(m.copy(face=reference.faces[FACES.indexOf(m.face)*9+4]))
                    }
                }
            }
            if(seq.isEmpty()) return
            val before=raw
            raw=raw.apply(seq)
            val targets=when(step.stage) {
                "FB" -> firstBlock
                "SB" -> secondBlock
                else -> step.pieces
            }
            val focus=targets.map { name ->
                name.map { letter ->
                    val actual=if(canRotate) letter else reference.faces[FACES.indexOf(letter)*9+4]
                    before.faces[FACES.indexOf(actual)*9+4]
                }.sorted().joinToString("")
            }.toSet()
            result+=step.copy(turns=seq,start=before.centered(),finish=raw.centered(),
                previewFaces=before.faces,focus=focus)
        }
        fun align(seq: List<Move>,up: Boolean) {
            if(seq.isEmpty()) return
            val face=if(up) "U" else "D"
            append(LessonStep(if(vi) "Đưa tâm đích về $face" else "Move target center to $face",
                seq.joinToString(" "),if(vi) "Xoay cả khối để đặt màu đã chọn ở mặt $face. Không xoay riêng một lớp."
                else "Rotate the entire cube to put the chosen center on $face.",seq,raw,raw,stage="SETUP"))
        }
        var inverted=top && planned.firstOrNull()?.stage in listOf("CROSS","CORNERS")
        if(inverted) {
            val up=CubeState().apply(pre).turn(half)
            align(allGrips.first { it.centers==up }.turns,true)
        }
        else align(pre,false)
        for(item in planned) {
            if(inverted && item.stage !in listOf("CROSS","CORNERS")) {
                align(listOf(half),false)
                inverted=false
            }
            if(!inverted) append(item) else {
                val map=CubeState().turn(half).faces
                fun rename(c: Char)=map[FACES.indexOf(c)*9+4]
                val seq=item.turns.map { it.copy(face=rename(it.face)) }
                val names=item.pieces.map { name -> name.map(::rename).joinToString("") }
                append(item.copy(title=(if(vi) "Tầng trên" else "Top layer")+" · "+names.joinToString(" "),
                    observation=names.joinToString("  ") { raw.centered().describe(it) },
                    reason=if(vi) "Ghép viên với các tâm ở tầng trên. Hoàn thành cả mặt U và hàng màu bên trước khi lật khối."
                        else "Match the piece with the centers on top. Complete U and the side rows before flipping.",
                    turns=seq,standard=seq,pieces=names))
            }
        }
        if(inverted) align(listOf(half),false)
        check(raw.isSolved())
        if(study.stage=="ALL") return result
        val first=result.indexOfFirst { it.stage==study.stage }
        if(first<0) return emptyList()
        val selected=result.drop(first).takeWhile { it.stage==study.stage }
        if(first==0) return selected
        val setup=result.take(first).flatMap { it.turns }
        return listOf(LessonStep(if(vi) "Chuẩn bị · ${study.stage}" else "Setup · ${study.stage}",
            study.stage,if(vi) "Tạo các điều kiện cần cho riêng chặng đã chọn." else "Set up the selected stage.",
            setup,start.centered(),selected.first().start,stage="SETUP",previewFaces=start.faces))+selected
    }

    private suspend fun solve(start: CubeState,method: Method,vi: Boolean,physical: Boolean,
                              study: Study,optimal: Boolean): List<LessonStep> {
        var stage="CROSS"
        var pieces=emptyList<String>()

        val steps=mutableListOf<LessonStep>()
        var cube=start.centered()
        val locked=mutableListOf<String>()
        fun text(v: String,e: String)=if(vi) v else e
        fun add(title: String,see: String,why: String,seq: List<Move>,id: String?=null,standard: List<Move> = seq) {
            if(seq.isEmpty()) return
            val before=cube
            cube=before.apply(seq)
            check(cube.aligned(locked)) { "Lost a solved piece during $title" }
            steps+=LessonStep(title,see,why,seq,before,cube,id,standard,stage,pieces)
        }
        suspend fun place(names: List<String>,actions: List<ActionMap>,title: String,why: String) {
            pieces=names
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
            pieces=names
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
                    add("${if(vi) match.a.name else match.a.english}  ·  $slot",names.joinToString("   ") { cube.describe(it) },
                        text("$d. Ghép góc D$slot với cạnh $slot rồi đưa cả cặp vào giữa hai tâm ${slot[0]} và ${slot[1]}. Dấu cộng phải giữ nguyên.",
                            "$d. Pair D$slot with $slot and insert between centers ${slot[0]} and ${slot[1]}. Keep the cross intact."),
                        match.turns,match.a.id)
                }
            }
            check(cube.aligned(names))
            locked+=names
        }
        val roux=method==Method.ROUX
        if(optimal) {
            stage=if(roux) "FB" else "CROSS"
            pieces=if(roux) firstBlock else crossPieces
            val shortest=optimalHint(cube,roux) ?: throw NoShortPath()
            add("$stage · ${shortest.size} HTM",stage,
                text("Chuỗi ngắn nhất tính theo lượt xoay mặt. Một lượt 180° được tính là một nước.",
                    "Shortest path in the face-turn metric. A half turn counts as one move."),shortest)
        }
        if(roux) {
            for(side in "LR") {
                stage=if(side=='L') "FB" else "SB"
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
            if(method==Method.BASIC && study.cross==0 && !optimal && !cube.aligned(crossPieces)) {
                val petals=mutableListOf<String>()
                for(side in "FRBL") {
                    val name="D$side"
                    pieces=listOf(name)
                    val path=search(cube.track(pieces),Tools3x3.outer.protect(petals)) {
                        it.mark(0)==home("U$side")
                    }
                    add(text("Hoa cúc · $side","Daisy · $side"),cube.describe(name),
                        text("Đưa nhãn D lên cạnh tâm U và căn màu $side với tâm bên. Giữ các cánh đã làm.",
                             "Bring the D sticker next to U, match the $side center and keep previous petals."),path)
                    petals+="U$side"
                }
            }
            for(f in "FRBL") {
                val piece="D$f"
                place(listOf(piece),Tools3x3.outer,text("Dấu cộng · $piece","Cross · $piece"),
                    text("Đưa nhãn D xuống đáy và khớp nhãn $f với tâm $f. Nếu chỉ khớp mặt D, các góc tầng đầu sẽ lệch màu bên.",
                        "Turn the D sticker down and line up $f with its center. Matching only D would leave the first layer misaligned."))
            }
            if(method==Method.BASIC) {
                stage="CORNERS"
                val corners=if(study.intuitiveCorners) maps(Tools3x3.u+(0..3).map { moves("R U R' U'").around(it) }) else Tools3x3.corner
                for(slot in slots) place(listOf("D$slot"),corners,
                    text("Góc tầng 1 · D$slot","First layer · D$slot"),
                    text("Tìm góc có ba màu D, ${slot[0]}, ${slot[1]}. Đặt góc vào giao điểm ba tâm, giữ dấu cộng sau chuỗi xoay.",
                        "Place the D, ${slot[0]}, ${slot[1]} corner where its three centers meet. Restore the cross at the end."))
                stage="MIDDLE"
                for(slot in slots) place(listOf(slot),Tools3x3.middle,
                    text("Cạnh tầng 2 · $slot","Middle edge · $slot"),
                    text("Đưa cạnh $slot vào giữa tâm ${slot[0]} và ${slot[1]}. Chuỗi xoay tạm mở một góc để chèn cạnh rồi trả góc về.",
                        "Insert $slot between ${slot[0]} and ${slot[1]}. Open a corner to make room for the edge, then restore the corner."))
            } else {
                stage="F2L"
                for((n,slot) in slots.withIndex()) {
                    if(!study.intuitivePairs) pair(n) else place(listOf("D$slot",slot),Tools3x3.corner,
                        text("Ghép cặp · $slot","Pair · $slot"),
                        text("Dùng U để đưa hai viên lại gần, mở khe và chèn cả cặp, sau đó đóng khe.",
                            "Bring the pieces together with U, open the slot, insert the pair and close it."))
                }
            }
        }
        stage=if(roux) "CMLL" else "OLL"
        pieces=if(roux) cornersU else cornersU+edgesU
        val fullOLL=!roux && (study.oll==2 || study.oll==0 && method==Method.FULL)
        val fullPLL=!roux && (study.pll==2 || study.pll==0 && method in listOf(Method.FULL,Method.MIXED))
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
            val see=category
            val name=match.a.name
            add("$title · $name",see,why,match.turns,match.a.id)
        }
        if(!roux && !fullOLL) {
            val lit=edgesU.count { cube.locate(it)/9==0 }
            last(text("Dấu cộng U","U cross"),"2-OLL",1..3,
                text("Đã có $lit/4 cạnh hướng lên. Lật các cạnh còn thiếu để tạo dấu cộng trên U, chưa cần khớp màu bên.",
                    "$lit/4 edges face up. Orient the other edges to make the U cross. Side colors can wait."),false) { it.oriented(edgesU) }
        }
        if(roux && study.fullCmll) {
            val u=upTurns.firstOrNull { cube.apply(it).aligned(cornersU) }
            if(u!=null) add("CMLL · AUF","U",text("Căn bốn góc.","Align all four corners."),u)
            else last("Full CMLL","CMLL",1..42,
                text("Định hướng và đổi chỗ bốn góc cùng lúc, giữ hai khối 1×2×3.",
                    "Orient and permute the corners together while preserving both blocks."),true) { it.aligned(cornersU) }
        } else if(fullOLL) last("Full OLL","OLL",1..57,
            text("So hình các ô U và các nhãn U ở sườn. Định hướng cả tám viên trong một lần để chỉ còn hoán vị.",
                "Match U stickers on top and sides. Orient all eight pieces together, leaving only permutation."),false) {
            it.oriented(edgesU+cornersU)
        } else last(if(roux) "CMLL 1" else text("Hướng góc U","Orient corners"),if(roux) "2-CMLL" else "2-OLL",if(roux) 1..7 else 4..10,
            if(roux) text("Chỉ nhìn bốn góc U. Lật nhãn U lên trên, giữ hai khối. Sáu cạnh sẽ được xử lý ở LSE.",
                "Orient the four U corners while keeping both blocks. Leave the six edges for LSE.")
            else text("Xoay hướng bốn góc để hoàn thành màu mặt U. Chuỗi này giữ hướng bốn cạnh của dấu cộng.",
                "Orient the corners to finish the U face without losing the four oriented edges."),false) { it.oriented(cornersU) }
        fun align(cornersOnly: Boolean) {
            val u=upTurns.firstOrNull { seq -> val c=cube.apply(seq)
                if(cornersOnly) c.aligned(cornersU) else c.isSolved() } ?: return
            add(text("Căn tầng trên","Align U"),"U",
                text("Các góc đã đúng thứ tự. Xoay U để các màu ở góc trùng với tâm bên tương ứng.",
                    "The corners are in order. Turn U to align their side stickers with the centers."),u)
        }
        if(!roux) stage="PLL"
        align(!fullPLL)
        if(!fullPLL) {
            last(if(roux) "CMLL 2" else text("Đổi góc U","Permute corners"),if(roux) "2-CMLL" else "2-PLL",if(roux) 8..9 else 1..2,
                text("So hai góc ở đầu mỗi hàng. Đổi đúng vị trí các góc trước để các cạnh còn lại có mốc căn màu.",
                    "Compare the ends of each row. Permute corners first to create reference points for the edges."),true) { it.aligned(cornersU) }
        }
        if(roux) {
            stage="LSE"
            pieces=Tools3x3.lsePieces.take(6)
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
