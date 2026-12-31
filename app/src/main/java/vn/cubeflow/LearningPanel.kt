package vn.cubeflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private fun Boolean.t(vi: String,en: String)=if(this) vi else en

@Composable fun LearningPanel(s: Session,p: Settings) {
    val course=s.lessons
    val vi=p.language=="vi"
    Segments(listOf(vi.t("Học từ khối đã xáo","Solve my cube"),vi.t("Luyện công thức","Case drills")),
        if(course.enabled) 0 else 1) { course.mode(it==0) }
    if(!course.enabled) {
        TrainerPanel(s,p)
        return
    }
    var picker by remember { mutableStateOf(false) }
    var roadmap by remember { mutableStateOf(false) }
    val synced by s.ble.synced.collectAsStateWithLifecycle()
    val step=course.active
    val ready=s.virtual || synced
    val g=s.guide
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(course.method.title(vi)+"  ▾",Modifier.weight(1f)) { picker=true }
        if(step!=null || course.complete) {
            Action(vi.t("Lộ trình","Steps")+"  ${minOf(course.index+1,course.plan.size)}/${course.plan.size}") { roadmap=true }
        }
        if(s.virtual && (step!=null || course.complete)) Action(vi.t("Xáo mới","Shuffle")) { course.shuffle() }
    }
    if(picker) MethodPicker(course,vi) { picker=false }
    if(roadmap && course.plan.isNotEmpty()) AppDialog(onDismissRequest={ roadmap=false }) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Label(course.method.title(vi),18,bold=true,modifier=Modifier.weight(1f))
                Action(vi.t("Xong","Done")) { roadmap=false }
            }
            Label(if(s.virtual) vi.t("Chạm một bước để tập lại từ thế đầu của bước đó.","Tap a step to practice it from its starting position.")
                else vi.t("Tiến độ theo các nước xoay trên GAN.","Progress follows your turns on the GAN."),14,ink.muted)
            course.plan.forEachIndexed { i,item ->
                val tint=when { i<course.index -> ink.good; i==course.index -> ink.blue; else -> ink.muted }
                Column(Modifier.fillMaxWidth().clip(tileShape).background(tint.copy(alpha=.08f))
                    .clickable(enabled=s.virtual) { course.restart(i); roadmap=false }.padding(10.dp)) {
                    Label((if(i<course.index) "✓ " else "${i+1}. ")+item.title,15,tint,true)
                    Label(item.turns.joinToString(" "),13,ink.text,mono=true)
                }
            }
        }
    }
    CardBox {
        when {
            !ready -> {
                Label(vi.t("Chờ đồng bộ 6 mặt","Waiting for 6 faces"),18,bold=true)
                Action(vi.t("Mở kết nối","Connection details")) { s.bluetoothOpen=true }
            }
            course.busy -> {
                Label(vi.t("Đang đọc thế Rubik…","Analyzing the cube…"),16,bold=true)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            course.invalid -> {
                Label(vi.t("Chưa lập được bài cho thế này. Hãy kiểm tra sáu mặt rồi thử lại.",
                    "Could not plan this state. Check all six faces and retry."),15,ink.warn)
                Action(vi.t("Đọc lại","Retry")) { if(s.virtual) course.analyze() else s.ble.readFaces() }
            }
            step!=null && g!=null -> {
                val left=course.plan.size-course.index-1
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Label(step.title,18,bold=true,modifier=Modifier.weight(1f))
                    Label(vi.t("Còn $left bước sau","$left more steps"),12,ink.muted)
                }
                GuideStrip(g)
                val hint=g.hint
                if(hint!=null) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Label(direction(hint,vi),14,if(g.wrong) ink.bad else ink.text,true,Modifier.weight(1f))
                        if(s.virtual) Action(vi.t("Xoay ","Turn ")+hint,primary=true) { s.data.mock.turn(hint) }
                    }
                }
                HorizontalDivider(color=ink.border)
                Label(vi.t("Nhận diện lúc đầu bước","At the start of this step"),13,ink.blue,true)
                Label(step.observation,14,mono=true)
                FaceStrip(course.preview(step),p)
                Label(vi.t("Mục tiêu và lý do","Goal and reason"),13,ink.blue,true)
                Label(step.reason,15)
                if(step.standard!=step.turns) {
                    Label(vi.t("Công thức M/U tương đương. Dòng hướng dẫn dùng các mặt ngoài để GAN ghi nhận được từng nước.",
                        "Equivalent M/U notation. Follow the outer turns above so GAN can register each move."),13,ink.muted)
                    Label(step.standard.joinToString(" "),14,mono=true)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(s.virtual) Action(vi.t("Tập lại bước","Retry step")) { course.restart(course.index) }
                    Action(vi.t("Phân tích lại","Replan")) { course.analyze() }
                }
            }
            else -> {
                Label(if(course.complete) vi.t("Đã giải đủ 6 mặt!","All six faces solved!")
                    else vi.t("Bắt đầu từ bất kỳ thế xáo nào","Start from any scramble"),19,
                    if(course.complete) ink.good else ink.text,true)
                if(course.complete) Label(vi.t("Hoàn thành ${course.plan.size} bước theo ${course.method.title(vi)}.",
                    "Completed ${course.plan.size} steps with ${course.method.title(vi)}."),14,ink.muted)
                Label(methodInfo(course.method,vi),14,ink.muted)
                Label(if(s.virtual) vi.t("Xáo ngẫu nhiên hoặc tự xoay bằng bàn phím bên dưới. Đổi phương pháp bằng nút phía trên.",
                    "Shuffle or use the keypad below. Use the button above to change methods.")
                    else vi.t("Xáo GAN tùy ý rồi dừng tay. Nếu đã có bài cũ, chọn Phân tích lại để bắt đầu từ thế mới.",
                        "Scramble your GAN and pause. Use Replan to replace an earlier lesson."),14)
                if(s.virtual) Action(vi.t("Xáo và học","Shuffle and learn"),Modifier.fillMaxWidth(),true) { course.shuffle() }
                else Action(vi.t("Đọc lại 6 mặt","Refresh faces")) { s.ble.readFaces() }
            }
        }
    }
    Label(vi.t("U trên · D dưới · F trước · B sau · R phải · L trái. DF → UR (D → R) nghĩa là cạnh DF ở UR, nhãn D hướng sang phải.",
        "U top · D bottom · F front · B back · R right · L left. DF → UR (D → R) means DF is at UR with D facing right."),13,ink.muted)
    Label(vi.t("Kéo hai ngón để đổi góc nhìn. Vặn hai ngón để xoay quanh trục nhìn. Chạm đúp để đặt lại.",
        "Drag two fingers to orbit, twist to roll, and double-tap to reset."),13,ink.muted)
}

private fun direction(m: Move,vi: Boolean): String {
    val face=when(m.face) {
        'U' -> vi.t("trên","top")
        'D' -> vi.t("dưới","bottom")
        'R' -> vi.t("phải","right")
        'L' -> vi.t("trái","left")
        'F' -> vi.t("trước","front")
        'M' -> vi.t("trái","left")
        else -> vi.t("sau","back")
    }
    val how=when(m.q) {
        1 -> vi.t("90° theo chiều kim đồng hồ","90° clockwise")
        2 -> "180°"
        else -> vi.t("90° ngược chiều kim đồng hồ","90° counterclockwise")
    }
    return if(m.face=='M') vi.t("Nhìn từ bên trái, xoay lớp giữa $how.","From the left, turn the middle slice $how.")
        else vi.t("Nhìn thẳng mặt $face, xoay $how.","Look at the $face face and turn $how.")
}

@Composable private fun MethodPicker(course: LessonSession,vi: Boolean,close: ()->Unit) {
    var chosen by remember { mutableStateOf(course.methods) }
    AppDialog(onDismissRequest=close) {
        CardBox {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Label(vi.t("Chọn cách học","Methods"),18,bold=true,modifier=Modifier.weight(1f))
                Action(vi.t("Xong","Done"),primary=true) { course.choose(chosen); close() }
            }
            Label(vi.t("Tích để lưu nhiều cách. Chạm tên để học ngay theo cách đó.",
                "Check several to save. Tap a name to use that method now."),13,ink.muted)
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                Method.entries.forEach { m ->
                    val active=m==chosen.first()
                    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=m in chosen,enabled=m !in chosen || chosen.size>1,
                            onCheckedChange={ on -> chosen=if(on) listOf(m)+chosen else chosen-m })
                        Column(Modifier.weight(1f).clickable { course.choose(listOf(m)+(chosen-m)); close() }.padding(vertical=5.dp)) {
                            Label(m.title(vi)+(if(active) "  ●" else ""),16,if(active) ink.blue else ink.text,true)
                            Label(m.path,12,ink.blue)
                            Label(methodInfo(m,vi),13,ink.muted)
                        }
                    }
                    HorizontalDivider(color=ink.border)
                }
            }
        }
    }
}
private fun methodInfo(m: Method,vi: Boolean)=when(m) {
    Method.BASIC -> vi.t("Giải từng tầng. Làm dấu cộng, đặt bốn góc, chèn bốn cạnh rồi xử lý tầng cuối.",
        "Solve layer by layer. Cross, four corners, four middle edges, then the last layer.")
    Method.TWO -> vi.t("Ghép 4 cặp F2L. Học 10 trường hợp OLL và 6 PLL, tách góc và cạnh.",
        "Pair four F2L slots. Learn 10 OLL and 6 PLL cases in separate corner and edge passes.")
    Method.MIXED -> vi.t("41 F2L · 10 OLL hai bước · 21 PLL một bước.",
        "41 F2L · 10 two-look OLL · 21 one-look PLL cases.")
    Method.FULL -> vi.t("41 F2L · 57 OLL · 21 PLL. Nhận dạng một lần cho mỗi phần của tầng cuối.",
        "41 F2L · 57 OLL · 21 PLL. One recognition pass per last-layer phase.")
    Method.ROUX -> vi.t("Dựng khối trái và phải 1×2×3. Xử lý góc bằng CMLL hai bước, kết thúc bằng 6 cạnh LSE.",
        "Build left and right 1×2×3 blocks, use two-look CMLL, then solve the last six edges.")
}
