# CubeFlow

**[Tải APK mới nhất](https://github.com/nhphung0/gan16-cube-trainer/releases/latest)** · [Trạng thái build](https://github.com/nhphung0/gan16-cube-trainer/actions)

Ứng dụng Android luyện Rubik 3×3 bằng tiếng Việt và tiếng Anh. Hỗ trợ Android 8 trở lên, OpenGL ES 3.0, chế độ ảo và cube GAN BLE Gen2/3/4. Dự án dùng Kotlin, Compose, Room và DataStore. Màu chỉ dùng khi vẽ, các phép xoay và phân tích dùng thứ tự URFDLB.

## Dùng thử

1. Trong mục **Assets** của bản phát hành, chọn tệp `CubeFlow-vX.Y.Z.apk` và cài lên điện thoại. Bản chính thức dùng mã gói `vn.cubeflow`. Nếu đã cài bản debug, hai bản có thể cùng tồn tại và lưu dữ liệu riêng. Mở bản chính thức để nhận cập nhật.
2. Trong **Học công thức**, nhấn tên bài để mở 142 bài. Kéo cube để đổi góc nhìn, chạm đúp để đặt lại. Vuốt vùng bên phải lên để mở đủ bàn phím. Chọn Mặt, Rộng hoặc Lớp giữa để thử các nước. Ba nút nghiêng mô phỏng con quay. Khi đi sai, làm theo ký hiệu đỏ cho đến khi hết lỗi.
3. Chọn **Cài đặt → Quét thiết bị**, cấp quyền, xoay cube để đánh thức và chọn đúng tên. Trên Android 8–11 có thể cần bật vị trí. Trên Android 12 trở lên, cấp quyền thiết bị ở gần. Để nối lại, mở ứng dụng và đánh thức cube đã lưu. Chọn **Rubik ảo** để ngắt và quên kết nối tự động.
4. Giữ đúng góc chuẩn và nhấn **Định tâm** hoặc xoay U bốn lần liên tiếp. Chỉ dùng **Đồng bộ mặt đã giải** khi cube thật đã giải đủ sáu mặt. Lệnh này đặt lại trạng thái bên trong cube. Khi bắt đầu bài trên cube đã giải, làm theo phần tạo thế trước khi luyện. Với cube đang trộn, tự đặt đúng thế. Nước rộng và lớp giữa được tách thành nước ngoài và xoay toàn khối trên cube có gyro.
5. Trong **Tráo & Giải**, chọn mục tiêu và làm theo từng bước. Nước đầu sau chuỗi tráo bắt đầu tính giờ, đạt mục tiêu sẽ lưu lượt. Chế độ toàn bộ dùng 20 nước ngẫu nhiên không thừa, chưa lấy mẫu đều toàn bộ không gian trạng thái WCA. Cross dừng khi xong dấu cộng D, F2L luyện một cặp còn thiếu, OLL dừng khi định hướng xong. PLL và LL dừng khi giải xong. PB, ao5 và ao12 được tính riêng theo mục tiêu. Mốc quan sát 8, 12, 15 và 17 giây theo [quy định WCA A3–A4](https://www.worldcubeassociation.org/regulations/).
6. Chọn một lượt ở **Phân tích** để xem lại, kéo thanh tiến độ hoặc chạm mốc CFOP. Các mốc giả định giải theo CFOP, dấu cộng ở D. Ứng dụng ước tính số lần đổi hướng từ mẫu gyro và tính khoảng ngừng giữa hai nước trên 350 ms.

## Build và kiểm thử

Dùng JDK 17, Android SDK Platform 35, Build Tools 35.0.0. Đặt `ANDROID_HOME` hoặc khai báo `sdk.dir` trong `local.properties`. Mở thư mục gốc trong Android Studio hoặc chạy từ PowerShell.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```

Trên máy đã chuẩn bị JDK và SDK riêng trong `.tools`, có thể dùng `.\build-local.ps1`. Trên macOS hoặc Linux chạy `chmod +x gradlew && ./gradlew assembleDebug testDebugUnitTest`. Báo cáo nằm ở `app/build/reports/tests/testDebugUnitTest/index.html`.

Bộ test dùng các gói tin công khai của GAN 16 UI trong `docs/ble-reference/captures`. Cần thử trực tiếp quyền Bluetooth, độ trễ, thứ tự trục gyro và kết nối lại trên cube thật. Gói mất làm ứng dụng yêu cầu đồng bộ và dừng lượt bị ảnh hưởng để tránh lưu sai thời gian.

Chạy `python tools/cases.py` từ gốc nếu cần tạo lại `app/src/main/assets/algorithms.json`. Script kiểm tra các nhóm thế không trùng sau khi quy đổi hướng, sinh thế ngược và kiểm tra giải về đúng trạng thái. Số thứ tự F2L theo thứ tự tạo của CubeFlow.

## Phát hành và cập nhật APK

Repo `nhphung0/gan16-cube-trainer` đã có khóa ký trong GitHub Actions Secrets. **Giữ nguyên khóa này** cho mọi phiên bản tiếp theo. Sau khi đẩy thay đổi lên `main`, đẩy một tag phiên bản cao hơn để tạo APK mới. Chẳng hạn, sau v1.0.0 có thể dùng `git tag v1.0.1` rồi `git push origin v1.0.1`. Workflow sẽ kiểm thử, ký và đăng APK kèm tệp SHA-256. Chỉ đẩy commit lên `main` sẽ chạy CI và giữ nguyên bản đang phát hành.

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

Sau khi đẩy mã lên repo, tạo tag mới theo dạng `vX.Y.Z` bằng Git.

```sh
git tag v1.0.0
git push origin v1.0.0
```

Workflow dùng phần số của tag cho versionName và số lần chạy workflow cho versionCode. Giữ nguyên workflow, mã gói và khóa ký qua các phiên bản. Dùng tag mới cao hơn mỗi lần phát hành. Bản đầu tiên cài thủ công từ Releases, tên tệp ví dụ `CubeFlow-v1.0.0.apk`.

Bản phát hành kiểm tra [GitHub Releases](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) khi mở, tối đa một lần mỗi 6 giờ. Có thể kiểm tra thủ công trong Cài đặt. CubeFlow kiểm tra dung lượng, SHA-256 nếu có, mã gói, phiên bản và chứng thư ký. Chỉ sau khi người dùng nhấn cập nhật, ứng dụng mới tải APK và mở trình cài đặt Android. Nếu hệ thống yêu cầu, cấp quyền cài ứng dụng không xác định cho CubeFlow rồi quay lại. Bản debug dùng khóa và mã gói khác, không thể cập nhật đè bằng APK phát hành.

## Tham chiếu

- [poliva/smartcube-web-bluetooth](https://github.com/poliva/smartcube-web-bluetooth/tree/2077416d6c828ec926dee424cf1bbfe4c0f25a47) dùng cho giao thức, UUID và bản ghi kiểm thử. Bản tham chiếu và giấy phép MIT nằm trong [docs/ble-reference](docs/ble-reference/LICENSE.txt).
- [Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions) và [FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider).
- Giao diện dùng huy hiệu hình học riêng và bảng màu có thể chỉnh từng mặt. Không kèm hình nhân vật hay tài sản đồ họa của nhà sản xuất.
