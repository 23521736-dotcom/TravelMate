# Hoàn thiện kiểm tra dữ liệu và phát hành TravelMate

Đợt này nối tiếp [báo cáo ngày 22/12](PROJECT_DATA_INTEGRITY_IMPLEMENTATION_20261222.md), tập trung vào hồ sơ, dữ liệu thành viên và công cụ kiểm tra trước khi phát hành.

## Phần đã hoàn thiện trong dự án

| Phạm vi | Kết quả |
|---|---|
| Ảnh đại diện | Form chỉnh hồ sơ và form hoàn thiện hồ sơ cùng đưa ảnh đã nén vào hàng chờ riêng theo UID. Bản chờ được ghi nguyên tử trên máy. WorkManager dùng lại đường dẫn cố định khi thử lại. Sau khi tải ảnh, transaction xác nhận phiên tài khoản và so sánh ảnh hiện tại trước khi cập nhật hồ sơ. Nếu ảnh đã được đổi ở nơi khác, màn đồng bộ cho xử lý bản chờ xung đột. |
| Đồng bộ ảnh với các bản sao hồ sơ | Lấy tên và URL mới nhất trong transaction trước khi cập nhật thành viên chuyến và tác giả review. Hai tài liệu của một review được sửa cùng lúc. Bản chờ avatar được giữ nếu bước cập nhật liên quan gặp lỗi cần thử lại. |
| Vai trò và thành viên | Tập trung thao tác thay đổi thành viên trong `FirestoreTripMembership`. Đổi vai trò và chuyển chủ ghi thông báo cùng giao dịch. Xóa thành viên luôn đi cùng chỉ mục `userTrips`. Khi xóa cả chuyến, mỗi cặp được dọn trong cùng batch và chủ được giữ đến giao dịch cuối. |
| Quy tắc và dữ liệu cũ | Thêm kiểm tra không được xóa lẻ thành viên hoặc chỉ mục, giữ quan hệ chủ khi chuyển quyền và giữ thông báo cho tài khoản đích. Công cụ `scripts/audit-trip-links.mjs` đọc các trường liên kết và xuất số đếm, gồm tài liệu chủ, chỉ mục thành viên, mã mời, mã chia sẻ và tổng số bản đăng ký cũ. |
| Phụ thuộc Node | Gỡ `node_modules` ở thư mục gốc khỏi Git, giữ nguyên file trên máy và giữ `package-lock.json` để tái lập bằng `npm ci`. |

Firestore giới hạn số lần đọc tài liệu khi quy tắc đánh giá một batch. Phần dọn thành viên được chia nhóm nhỏ để mỗi cặp thành viên và chỉ mục có thể được kiểm tra bằng `existsAfter()`. [Điều kiện và giới hạn của Firestore Security Rules](https://firebase.google.com/docs/firestore/security/rules-conditions)

## Kiểm thử đã xác nhận

- Firebase Emulator đạt **12 ca**. Bao gồm chuyển chủ và nhận thông báo, cấm xóa lẻ liên kết, quyền cập nhật avatar theo UID, kiểm kê dữ liệu cũ không sửa tài liệu, xác thực email và đặt lại mật khẩu bằng tài khoản giả lập. Auth Emulator giữ mã hành động trong môi trường thử. [Firebase Authentication Emulator](https://firebase.google.com/docs/emulator-suite/connect_auth)
- Công cụ kiểm kê phát hiện đúng dữ liệu mẫu thiếu chủ, thiếu chỉ mục, thiếu mã mời và thiếu mã chia sẻ. Kiểm tra lại dữ liệu mẫu xác nhận công cụ chỉ đọc.
- JVM đạt **92 ca**, 0 lỗi. Ca gateway khách sạn live được tắt theo mặc định.
- Pixel 9 đạt **37 ca Android**. Ca mới xác nhận hàng chờ avatar ghi và mở lại được, giữ bản gốc, cách ly theo UID và dọn được bản xung đột.
- Lượt Android có thêm hai ca Goong live chưa đạt. REST trên giả lập báo `Trust anchor for certification path not found`, bản đồ native không nạp được style. Kiểm tra riêng trên Windows với xác minh TLS bật cho kết quả HTTP 200 cho REST (5 gợi ý) và HTTP 200 cho style MapTiles (JSON hợp lệ). Chưa xác minh lại được việc dựng bản đồ native trên giả lập này.
- Build debug, APK kiểm thử và release R8 đều thành công. APK release ký bằng khóa debug để thử trên Pixel 9 đã mở được đăng nhập, đặt lại mật khẩu và đăng ký, với **0 crash** trong lượt thử. Giả lập được cài lại bản debug sau khi kiểm tra.
- Kiểm tra cài sạch từ lockfile bằng `npm ci --ignore-scripts` trong thư mục thử đã cài được 187 gói. Git đã đưa việc bỏ theo dõi 5.504 file phụ thuộc và quy tắc bỏ qua vào phần staged riêng.

## Kiểm tra lại ở máy phát triển

```powershell
npm ci
npm ci --prefix firestore-tests
firebase emulators:exec --project demo-travelmate-integrity --config firebase.audit.json --only firestore,auth 'node --test firestore-tests/rules.test.mjs firestore-tests/auth.test.mjs'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:assembleRelease
```

Trong app, vào **Hồ sơ → Sửa hồ sơ**, chọn ảnh và lưu khi ngoại tuyến. Mở **Hồ sơ → Cài đặt → Trạng thái đồng bộ** để tìm mục **Ảnh đại diện**. Đóng app rồi mở lại, kiểm tra mục vẫn còn. Sau khi có mạng, kiểm tra ảnh đã cập nhật trong hồ sơ và mục chờ đã được xử lý. Thực hiện với tài khoản QA nếu cần kiểm tra dữ liệu thật.

Ca ngoại tuyến trên chỉ thay ảnh. Khi cùng lần lưu có sửa tên hiển thị, vị trí, giới thiệu hoặc sở thích, phần văn bản cần kết nối Firestore trước khi ảnh được đưa vào hàng chờ.

## Trạng thái production

Phiên Firebase CLI của máy đã hết hạn. Đợt này chưa xác minh dữ liệu production bằng bộ đếm mới và chưa triển khai rules lên dự án đang dùng. Có thể khôi phục phiên CLI bằng `firebase login --reauth` với tài khoản quản trị phù hợp. Đợt này không ghi dữ liệu lên Firestore production.

Khi có quyền đọc quản trị hợp lệ, chạy công cụ với Google Application Default Credentials. Nếu kết quả `moreTrips` là `true`, số đếm chỉ bao phủ mẫu đã lấy. Dùng `--all` để đọc theo trang và đối chiếu thêm chiều ngược từ `userTrips` về chuyến và thành viên. Công cụ đếm tài liệu đăng ký cũ và không đọc nội dung của chúng.

```powershell
node scripts/audit-trip-links.mjs --project PROJECT_ID --limit 100
node scripts/audit-trip-links.mjs --project PROJECT_ID --all
```

Trước khi phát hành rules, cần đối chiếu dữ liệu cũ thiếu liên kết chỉ mục hoặc mã mời với bản nguồn. Việc dọn tài liệu đăng ký cũ, ảnh Supabase cũ chưa xác định được chủ, và cập nhật rules production cần thao tác quản trị riêng. Quét CCCD bằng camera thật và nhận email trên hộp thư thật vẫn là các ca cần người kiểm tra có thiết bị và tài khoản thử.

Bằng chứng chạy được lưu ở `app/build/finalization-20261224/`.
