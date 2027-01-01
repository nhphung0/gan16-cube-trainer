# CubeFlow

**[Tải APK mới nhất](https://github.com/nhphung0/gan16-cube-trainer/releases/latest)** · [Trạng thái build](https://github.com/nhphung0/gan16-cube-trainer/actions)

Ứng dụng Android luyện Rubik 3×3 bằng tiếng Việt và tiếng Anh. Hỗ trợ Android 8 trở lên, OpenGL ES 3.0, chế độ ảo và cube GAN BLE Gen2/3/4. Dự án dùng Kotlin, Compose, Room và DataStore. Màu chỉ dùng khi vẽ, các phép xoay và phân tích dùng thứ tự URFDLB.

## Dùng thử

1. Trong mục **Assets** của bản phát hành, chọn tệp `CubeFlow-vX.Y.Z.apk` và cài lên điện thoại. Bản chính thức dùng mã gói `vn.cubeflow`. Nếu đã cài bản debug, hai bản có thể cùng tồn tại và lưu dữ liệu riêng. Mở bản chính thức để nhận cập nhật.
2. Trong **Học công thức** chọn **Học từ khối đã xáo** hoặc **Luyện công thức**. Ở chế độ luyện, chạm vào tên bài để mở thư viện 205 bài, lọc theo phương pháp, chặng học và trạng thái ôn tập. Kéo hai ngón để đổi góc nhìn, vặn hai ngón để xoay quanh trục nhìn, chạm đúp để đặt lại. Chạm **Bàn phím** ở thanh ghim dưới cùng để mở lưới 3×6. Chọn Mặt, Rộng hoặc Lớp giữa để thử các nước. Khi không có gợi ý, ba nút nghiêng mô phỏng con quay. Khi đi sai, làm theo ký hiệu đỏ cho đến khi hết lỗi.
3. Bật Bluetooth, ngắt kết nối CubeStation và xoay một mặt để đánh thức Rubik. Nhấn **Kết nối GAN** phía trên Rubik ảo bên trái, chọn **Quét thiết bị**, cấp quyền rồi chạm vào đúng tên GAN. Trên Android 8–11 bật vị trí và cấp quyền vị trí. Trên Android 12 trở lên cấp quyền thiết bị ở gần. Ứng dụng nhớ thiết bị để tự nối lại. Chọn **Rubik ảo** để ngắt và quên kết nối tự động.
4. Sau khi đồng bộ, chạm tên GAN để xem pin, thế hệ giao thức và 54 ô màu theo thứ tự U R F D L B. Nhấn **Đọc lại 6 mặt** để lấy trạng thái đã lưu trong Rubik ngay cả khi đang trộn. **Gyro ✓** chỉ xuất hiện khi có dữ liệu con quay gần đây. Giữ Trắng trên, Xanh lá trước rồi nhấn **Định tâm**. Kiểm tra quaternion và góc nghiêng trong bảng kết nối. Nếu firmware dùng trục khác, đặt khối về tư thế chuẩn trước khi chọn **Chỉnh trục gyro**. Định tâm bằng bốn lần U tắt mặc định. Chỉ dùng **Đồng bộ mặt đã giải** khi cube thật đã giải đủ sáu mặt. Lệnh này đặt lại trạng thái bên trong cube. Để tập một công thức có sẵn trên GAN đã giải, làm theo phần tạo thế trước khi luyện. Để học trên GAN đang xáo, chọn **Học từ khối đã xáo**. Nước rộng và lớp giữa được tách thành nước ngoài và xoay toàn khối trên cube có gyro.
5. Trong **Tráo & Giải**, chọn mục tiêu và làm theo từng bước. Nước đầu sau chuỗi tráo bắt đầu tính giờ, đạt mục tiêu sẽ lưu lượt. Chế độ toàn bộ mặc định lấy mẫu trạng thái hợp lệ đồng đều, loại trạng thái đã giải và cách đích một nước theo [WCA 4b3](https://www.worldcubeassociation.org/regulations/#4b3). Bộ giải Kotlin đảo ngược lời giải để tạo chuỗi xáo trên luồng nền. Chuỗi có thể dài hơn chuỗi thi đấu. CubeFlow chỉ dùng để tập luyện, chưa được WCA chứng nhận. Tắt **Xáo ngẫu nhiên theo trạng thái** để dùng 20 nước ngẫu nhiên khi bấm giờ. Cross dừng khi xong dấu cộng theo màu đáy đã chọn, F2L luyện một cặp còn thiếu, OLL dừng khi định hướng xong. PLL và LL dừng khi giải xong. PB, ao5 và ao12 được tính riêng theo mục tiêu. Mốc quan sát 8, 12, 15 và 17 giây theo [quy định WCA A3–A4](https://www.worldcubeassociation.org/regulations/).
6. Chọn một lượt ở **Phân tích** để xem lại, kéo thanh tiến độ hoặc chạm mốc Cơ bản, CFOP hay Roux. Các lượt cũ có mục tiêu FULL vẫn được phân tích theo CFOP. Ứng dụng so sánh 6 mặt đáy cho CFOP/Cơ bản và 24 hướng cầm cho Roux. Nếu nhiều hướng hoàn thành cùng số chặng, ứng dụng ưu tiên hướng hoàn thành các chặng đầu sớm hơn. Ứng dụng ước tính số lần đổi hướng từ mẫu gyro và tính khoảng ngừng giữa hai nước trên 350 ms.

## Học từ trạng thái hiện tại

Trong **Học công thức → Học từ khối đã xáo**, mở **Cơ bản ▾** để tích các phương pháp muốn lưu. Chạm tên để chọn cách đang học. Với Rubik ảo, nhấn **Xáo và học** hoặc dùng bàn phím. Với GAN, đồng bộ 6 mặt rồi xáo tùy ý và dừng tay để CubeFlow nhận diện. Khi đang theo một bài mà muốn đổi thế, chọn **Phân tích lại**. Ứng dụng lập bài từ 54 ô hiện tại, không cần biết chuỗi xáo ban đầu.

**Nếu bài mở đầu bằng x2**, giữ các lớp cố định và lật cả khối 180°. Từ tư thế trắng trên, xanh lá trước, lật theo x2 sẽ đưa trắng xuống đáy và xanh dương ra trước. Nếu bạn lật ngang theo z2 để giữ xanh lá ở trước, bước đặt tâm cũng nhận tư thế đó. Chờ gyro chuyển bước hoặc chọn nút xác nhận đúng màu tâm phía trước. Nước xoay mặt vô tình phát sinh lúc lật được giữ lại để tính lại bài.

Sau khi lật, **R** luôn chỉ mặt bên tay phải theo hướng cầm đang học. Với z2 đó là tâm cam trên bảng màu mặc định. Đối chiếu dòng màu tâm trên, trước và phải. Nếu bạn xoay đúng tay mà ứng dụng nhận mặt đối diện, chạm **Ngược hai mặt? Đồng bộ theo hướng cầm**. Nếu hướng ban đầu đã lệch, đặt trắng trên, xanh lá trước rồi nhấn **Định tâm**.

| Cách học | Lộ trình |
| --- | --- |
| Cơ bản | Dấu cộng D, từng góc dưới, từng cạnh giữa, OLL và PLL hai bước |
| CFOP 2-Look | Dấu cộng, F2L, 10 trường hợp định hướng, 6 trường hợp hoán vị |
| CFOP kết hợp Full PLL | Dấu cộng, F2L, OLL hai bước, 21 PLL |
| Full CFOP | Dấu cộng, 41 F2L, 57 OLL, 21 PLL |
| Roux | Hai khối 1×2×3, CMLL hai bước hoặc 42 thế, LSE theo EO, UL/UR và 4c |

Mỗi bước có hình sáu mặt lúc bắt đầu, dấu hiệu nhận dạng, mục tiêu, lý do và hướng xoay khi nhìn thẳng vào mặt được chỉ định. Màu của U, D, F, B, R, L theo tâm tương ứng. Đổi góc nhìn chỉ thay đổi camera. Mở **Lộ trình** để xem những bước còn lại hoặc tập lại bất kỳ bước nào trên khối ảo. Khi tập với GAN, bật gyro để theo dõi các bước xoay toàn khối. Nếu thiếu gyro lúc lập bài, ứng dụng quy đổi sang mặt ngoài. Riêng LSE cho chọn giữa M/U có gyro và cách quy đổi. Đường giải ưu tiên trình tự học, có thể dài hơn đường giải ít nước nhất.

### Chọn bài và đọc mũi tên

Mở bộ chọn phương pháp, tích cách học, chọn **Tùy chỉnh từng giai đoạn** rồi nhấn **Xong**. Chọn trắng (mặc định), vàng, hướng có nhiều viên đúng nhất hoặc **Đang cầm** để giữ hướng hiện tại khi bắt đầu. Ở chế độ Cơ bản, có thể tạo hoa cúc, làm tầng đầu ở trên rồi lật, hoặc làm dấu cộng ở dưới. Chọn một chặng riêng rồi **Xáo và học** để khối ảo bỏ qua các bước chuẩn bị. Với GAN, làm theo bước chuẩn bị để đưa khối thật vào đúng thế. Gợi ý Cross và FB tìm đường ngắn nhất theo số lần xoay mặt đến 8 nước cho hướng đã chọn. Nếu không tìm thấy, dùng **Phân tích lại từ đây**.

Mũi tên liền ở phía trước, nét đứt khác màu ở phần bị che. Viền nhãn nét đứt chỉ mặt quay ra sau. Một vòng giữa chỉ M/E/S. Hai vòng ngoài ⟳ chỉ xoay cả khối x/y/z. Khi lỡ xoay một mặt, hoàn tác theo gợi ý hoặc lật xong rồi dùng **Đã lật xong** để tiếp tục. **Nhìn gợi ý** đưa mặt cần xoay về phía người xem, chạm đúp hoặc bấm **Góc nhìn** để trở về. Nút lưới cuối thanh dưới bật tắt làm mờ. Trong **Cài đặt** chọn giữ màn hình sáng (mặc định bật), định tâm bằng bốn lần U, màu, tốc độ 120/200/320 ms, kiểu mặt sau, giao diện và xoay dọc.

### Đồng hồ và luyện công thức

Trong thời gian quan sát, mốc 15 giây chuyển sang +2 và mốc 17 giây kết thúc ở DNF nếu chưa xoay. Khối chưa bắt đầu giải không tạo bản ghi phát lại. Khi giải xong có thể chỉnh +2/DNF, xóa có xác nhận hoặc mở ngay bản phát lại. Với Cross và FB, bộ tráo bỏ qua những thế chỉ cần một nước để đạt mục tiêu.

Khi luyện công thức, chọn màu đáy trước khi làm theo sơ đồ. Cầm đúng hướng với mặt trên và mặt trước như hình. Nếu mất gyro, có thể xác nhận bước xoay khối thủ công. Mỗi nước công thức được tính một lần vào TPS. Với bài một nước, thời gian được đo từ lúc hiện bài đến khi hoàn thành.

### Quản lý lượt giải

Trong **Phân tích**, chọn mục tiêu để lọc. Khi xem tất cả, biểu đồ và trung bình dùng cùng mục tiêu với lượt mới nhất. Chọn **Chỉnh sửa** để bật tắt +2/DNF hoặc xác nhận xóa. **Xuất** lưu tất cả lượt vào tệp JSON hoặc CSV theo định dạng CubeFlow, gồm các nước và gyro. **Nhập** kiểm tra toàn bộ tệp trước khi lưu, bỏ qua lượt trùng thời điểm, mục tiêu và chuỗi xáo. Không thay đổi lịch ôn khi nhập lượt giải.

Tham khảo [CFOP của J Perm](https://jperm.net/3x3/cfop/ll), [CMLL cơ bản](https://tutorial.rouxers.com/beginners/cmll.html) và [LSE](https://joshuapurushothaman.github.io/rouxtorial/LSE/).

## Build và kiểm thử

Dùng JDK 17, Android SDK Platform 35, Build Tools 35.0.0. Đặt `ANDROID_HOME` hoặc khai báo `sdk.dir` trong `local.properties`. Mở thư mục gốc trong Android Studio hoặc chạy từ PowerShell.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```

Trên máy đã chuẩn bị JDK và SDK riêng trong `.tools`, có thể dùng `.\build-local.ps1`. Trên macOS hoặc Linux chạy `chmod +x gradlew && ./gradlew assembleDebug testDebugUnitTest`. Báo cáo nằm ở `app/build/reports/tests/testDebugUnitTest/index.html`.

Bộ test dùng các gói tin công khai của GAN 16 UI trong `docs/ble-reference/captures`. Cần thử trực tiếp quyền Bluetooth, độ trễ, thứ tự trục gyro và kết nối lại trên cube thật. Khi thiếu nước xoay trên GAN Gen 3/4, CubeFlow thử đọc lịch sử của khối trước khi yêu cầu đồng bộ sáu mặt. Gói lịch sử chỉ chứa nước xoay nên thời điểm của nước khôi phục là ước tính. Nếu mất quá nhiều gói hoặc hết thời gian chờ, ứng dụng đồng bộ lại và dừng lượt bị ảnh hưởng.

Chạy `python tools/cases.py` từ gốc nếu cần tạo lại `app/src/main/assets/algorithms.json`. Script kiểm tra các nhóm thế không trùng sau khi quy đổi hướng, sinh thế ngược và kiểm tra giải về đúng trạng thái. Số thứ tự F2L theo thứ tự tạo của CubeFlow.

## Phát hành và cập nhật APK

Repo `nhphung0/gan16-cube-trainer` đã có khóa ký trong GitHub Actions Secrets. **Giữ nguyên khóa này** cho mọi phiên bản tiếp theo. Sau mỗi lần đẩy lên `main`, [Release APK](.github/workflows/release.yml) lấy tag `vX.Y.Z` cao nhất và tăng Z một đơn vị. Workflow kiểm thử, ký và đăng APK kèm SHA-256, tự tạo tag tại commit đã kiểm thử. Nếu đã có commit mới hơn trên `main`, bản cũ được bỏ qua.

### Thiết lập ban đầu cho bản fork

Dùng repo GitHub công khai để ứng dụng có thể truy cập Releases mà không nhúng token vào APK. Bật Actions và cho phép workflow phát hành ghi vào Contents. Tất cả thay đổi gửi lên repo và pull request đều chạy CI. Workflow phát hành đọc chủ repo và tên repo trực tiếp từ GitHub. Khi build thủ công, đặt `CF_OWNER`, `CF_REPO`, `CF_VERSION`, `CF_CODE` trước khi chạy Gradle. Nếu chưa cấu hình, ứng dụng bỏ qua kiểm tra tự động.

Tạo khóa **một lần** ở ngoài repo, giữ bản sao lưu riêng. Trong PowerShell có JDK 17 trên PATH, chạy các lệnh sau. Nếu dùng bộ công cụ tại chỗ, có thể gọi `keytool.exe` trong thư mục bin của JDK ở `.tools/jdk-files`.

```powershell
keytool -genkeypair -keystore "$HOME\cubeflow.jks" -storetype JKS -alias cubeflow -keyalg RSA -keysize 3072 -validity 10000
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\cubeflow.jks")) | Set-Clipboard
```

Trong **Settings → Secrets and variables → Actions → New repository secret**, tạo các secret sau. Không commit khóa hay chuỗi Base64.

| Secret | Giá trị |
| --- | --- |
| `KEYSTORE_BASE64` | Chuỗi vừa sao chép |
| `KEYSTORE_PASSWORD` | Mật khẩu kho khóa |
| `KEY_ALIAS` | `cubeflow` |
| `KEY_PASSWORD` | Mật khẩu của khóa |

Đẩy mã lên `main` để phát hành. Workflow dùng phần số của tag cho `versionName` và số lần chạy workflow cho `versionCode`. Giữ nguyên workflow, mã gói và khóa ký qua các phiên bản. Bản đầu tiên cài thủ công từ Releases, tên tệp ví dụ `CubeFlow-v1.0.0.apk`.

Bản phát hành kiểm tra [GitHub Releases](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) khi mở, tối đa một lần mỗi 6 giờ. Có thể kiểm tra thủ công trong Cài đặt. CubeFlow kiểm tra dung lượng, SHA-256 nếu có, mã gói, phiên bản và chứng thư ký. Chỉ sau khi người dùng nhấn cập nhật, ứng dụng mới tải APK và mở trình cài đặt Android. Nếu hệ thống yêu cầu, cấp quyền cài ứng dụng không xác định cho CubeFlow rồi quay lại. Bản debug dùng khóa và mã gói khác, không thể cập nhật đè bằng APK phát hành.

## Tham chiếu

- [poliva/smartcube-web-bluetooth](https://github.com/poliva/smartcube-web-bluetooth/tree/2077416d6c828ec926dee424cf1bbfe4c0f25a47) dùng cho giao thức, UUID và bản ghi kiểm thử. Bản tham chiếu và giấy phép MIT nằm trong [docs/ble-reference](docs/ble-reference/LICENSE.txt).
- [Bản ghi GAN 16 UI Gen 4](docs/ble-reference/captures/fixture_GAN16ui_FF89_gan-gen4_2026-10-19T17-09-34.json), [danh sách thiết bị GAN](https://github.com/afedotov/gan-web-bluetooth#gan-smart-cubes) và [quy ước trục con quay](https://github.com/afedotov/gan-cube-sample/blob/main/src/index.ts#L61-L69).
- [Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions) và [FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider).
- Giao diện dùng huy hiệu hình học riêng và bảng màu có thể chỉnh từng mặt. Không kèm hình nhân vật hay tài sản đồ họa của nhà sản xuất.
