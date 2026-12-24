# Triển khai rà soát dữ liệu TravelMate

Đợt triển khai này xử lý các lỗi được ghi trong [bản rà soát ngày 22/12](PROJECT_CODE_DATA_AUDIT_20261222.md). Các ca ghi lên Firestore dùng một chuyến QA riêng. Bộ quy tắc truy cập được chạy với dự án giả lập `demo-travelmate-integrity`. Bản sao mã nguồn và schema trước khi bắt đầu được lưu ngoài workspace tại `TravelMate-feature-work-backups/20261222-073204-data-integrity`.

## Công việc theo từng đợt

| Đợt | Thay đổi | Dữ liệu và quan hệ được kiểm tra |
|---|---|---|
| 0. Mốc kiểm tra | Giữ bản sao trước khi sửa, chuẩn bị thông tin chuyến, ảnh URL mẫu và hoạt động QA. | Có trường bổ sung ở root, ngày và hoạt động để phát hiện mất dữ liệu khi cập nhật. |
| 1. Chuyến đi và lịch trình | Tách cập nhật thông tin, bìa và lịch trình. Dùng transaction so sánh bản gốc trước khi ghi thay đổi. Giữ trường Firestore chưa có trong model. | Chủ chuyến, ảnh, hoạt động và trường ngoài form còn nguyên sau sửa tên. Sửa trùng cùng trường có trạng thái xung đột. |
| 2. Room và đồng bộ | Nâng Room lên schema 8, lưu mã thao tác, bản gốc và UID thực hiện cho hàng chờ. WorkManager chịu trách nhiệm gửi các thao tác đã lưu cục bộ. | Xác nhận theo mã của bản đã gửi. Một kết quả đọc thiếu từ cache hoặc server chưa đủ điều kiện loại bản ghi cục bộ. Bản sửa chuyến cũ thiếu dữ liệu đối chiếu hiện trạng thái xung đột để người dùng kiểm tra. |
| 3. Thành viên và hồ sơ | Ghi giao dịch cho đổi quyền, chuyển chủ, tham gia và rời chuyến. Lưu dữ liệu CCCD quét QR ở nhánh hồ sơ riêng theo UID. Chuyển đăng ký và khôi phục mật khẩu sang email của Firebase Auth. | Vai trò, chủ chuyến và chỉ mục người dùng phải khớp. Quy tắc giới hạn quyền đọc dữ liệu định danh và đóng đường ghi của luồng đăng ký cũ trên emulator. |
| 4. Ảnh, review và xóa chuyến | Có trạng thái xóa trên Firestore, khóa ghi bản ghi con, dọn file và tài liệu con trước khi xóa root. Bảo toàn file còn được dùng làm bìa hoặc ảnh hoạt động. Review có hàng chờ ảnh cục bộ, khóa lưu lại sau xóa và ghi cùng lúc hai bản review. | Ảnh mỗi chuyến có ID và thứ tự phân trang ổn định. Các review mới có đường dẫn ảnh theo ID review để xác định phạm vi dọn. |
| 5. Chỗ ở, tiền, địa điểm và thông báo | Dùng ID lưu trú ổn định theo lựa chọn, kiểm tra phiên bản khi sửa và giữ quan hệ với chuyến. Sửa chi tiêu theo trường giữ nguyên người tạo. Yêu thích ghi snapshot địa điểm. Thông báo dùng cửa sổ dữ liệu mở rộng. | Dữ liệu shortlist giữ ngày, số khách và phòng. Hai bản cập nhật thông báo liên tiếp giữ các ID đã nạp. Địa điểm đã lưu có thể hiển thị khi nguồn tìm kiếm tạm lỗi và Firestore còn bản snapshot. |
| 6. Cấu trúc | Tách các thao tác ghi Firestore của chuyến và chi tiêu, mapper cập nhật lịch trình, cùng các tab và hộp thoại khỏi màn chi tiết chuyến. | Giữ route Android hiện có. Mỗi đường ghi chính có chỗ tập trung để kiểm tra điều kiện và xử lý xác nhận. |

## Kết quả kiểm tra đã xác nhận

| Kiểm tra | Kết quả |
|---|---|
| Firestore Emulator | 9 ca đạt. Có kiểm tra Viewer/Editor/Owner, mã mời và chỉ mục, chuyển chủ, khóa ghi và xóa chuyến, phạm vi CCCD, hai bản review, snapshot yêu thích, tạo chuyến và giữ liên kết shortlist. |
| Build debug và JVM | `assembleDebug`, `testDebugUnitTest` và `assembleDebugAndroidTest` thành công. JVM có 92 ca đạt, 0 lỗi và một ca gateway khách sạn live được tắt theo mặc định. |
| Gateway khách sạn sandbox | 1/1 đạt khi bật kiểm thử riêng. Kiểm tra tìm khách sạn, xem chi tiết, ảnh, review và báo giá USD. |
| Pixel 9, bộ kiểm thử Android | 38/38 đạt. Có Room migration, điều hướng Home, form chuyến và lịch trình, chi tiêu, album, shortlist và hai ca Goong live. |
| Build và smoke test R8 | `assembleRelease` thành công. APK release ký bằng khóa debug để cài thử trên Pixel 9, mở đủ 4 mục Home và vào chi tiết chuyến từ Lịch trình. Tiến trình còn chạy, log crash của app có 0 lỗi. |
| Đổi tên qua giao diện Pixel 9 | Firestore giữ đúng ảnh, ba ngày lịch trình, hoạt động QA, trường bổ sung ở root/ngày/hoạt động, ngân sách, chủ và chỉ mục chuyến. |
| Mất mạng, đóng app rồi mở lại | Tên mới hiển thị từ Room khi app được mở lại offline. Firestore còn tên cũ khi thiết bị offline và nhận tên sau khi kết nối lại. Các liên kết kiểm tra vẫn đúng. |
| Hai bản sửa cùng trường tên | Lưu bản A khi offline, đổi trường tên lần nữa trên dữ liệu QA ở Firestore, rồi kết nối lại. App báo xung đột, bản trên server còn nguyên và nút bỏ bản chờ đưa giao diện về đúng tên trên server. Chuyến thử đã được dọn. |
| Chi tiêu và dọn chuyến QA | Khoản 12,50 USD hiển thị sau khi mở lại app. Sửa thành 15,75 USD giữ đúng ID, tác giả, loại tiền và chuyến. Sau khi xóa, root, thành viên và chỉ mục trả 404. Truy vấn khoản chi và nhật ký theo chuyến trả 0 bản ghi. |

## Cách thử lại qua app

1. Trong **Trang chủ**, dùng **Đổi chuyến** để chọn một chuyến thử riêng có ít nhất một hoạt động và một ảnh. Mở chuyến, đổi tên rồi vào tab **Lịch trình** và **Ảnh** kiểm tra nội dung vẫn còn.
2. Mở form sửa, đổi tên, bật chế độ máy bay rồi bấm **Lưu thay đổi**. Đóng hẳn ứng dụng và mở lại khi vẫn offline. Mở chuyến để xem tên mới, sau đó kết nối mạng và kiểm tra mục **Trạng thái đồng bộ**.
3. Tạo khoản chi `12.50 USD`, mở lại app, chỉnh thành `15.75 USD` rồi kiểm tra mục chi tiêu. Khi kiểm tra Firestore, đối chiếu cùng ID, `tripId`, `userId` và `currency` trước/sau khi sửa.
4. Lưu một chỗ ở vào shortlist, mở lại để kiểm tra ngày, khách và phòng. Sửa ghi chú và xác nhận app giữ cùng mục lưu trú. Xóa chỉ trên chuyến thử.
5. Trên Firebase Emulator, dùng tài khoản chủ, Editor và Viewer kiểm tra cùng một chuyến. Đổi quyền và chuyển chủ rồi đối chiếu root chuyến, danh sách thành viên và chỉ mục của từng tài khoản.

Các lệnh chạy tại thư mục dự án trên Windows.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
npm ci --prefix firestore-tests
firebase emulators:exec --project demo-travelmate-integrity --config firebase.audit.json --only firestore 'node --test firestore-tests/rules.test.mjs'
```

## Điều kiện trước khi phát hành rộng

- Quy tắc mới vẫn ở repo và môi trường thử. Cần kiểm kê chuyến cũ thiếu thành viên, chỉ mục, `inviteCodes` hoặc `shareTokens` trước khi triển khai. Luồng tham gia hiện tra cứu mã qua các tài liệu chỉ mục.
- Hồ sơ CCCD cũ được đọc tương thích cho chính tài khoản. Khi lưu lại QR, app chuyển dữ liệu sang nhánh riêng. Chưa di chuyển hàng loạt hồ sơ cũ hoặc dọn tài liệu đăng ký cũ trên Firestore. Quản trị viên cần phân quyền cho đợt xử lý dữ liệu đó.
- Hàng chờ và dọn ảnh review mới đã được triển khai. Ảnh review cũ có đường dẫn thiếu ID review cần đối soát quyền sở hữu trước khi dọn. Avatar chưa có hàng chờ bền qua lần đóng app giữa bước tải ảnh và cập nhật hồ sơ.
- Phần lưu trú tiếp tục dùng shortlist. Phạm vi này giữ dữ liệu lưu trú trong chuyến và chưa đi qua thanh toán hoặc đặt phòng thật.
- Cần kiểm thử tiếp các ca đa thiết bị, mất mạng giữa từng bước tải ảnh Supabase, quét QR mẫu trên thiết bị thực và email xác thực với tài khoản thử. Việc tách tiếp phần điều phối thành viên khỏi repository, dọn thư mục phụ thuộc đang được Git theo dõi và kiểm tra các khóa nhà cung cấp hiện có phù hợp với đợt riêng.

Bằng chứng chạy ở `app/build/data-integrity-20261222/`. Hai chuyến QA đã được dọn, cả sáu tài liệu root, thành viên và chỉ mục trả 404 khi kiểm tra lại. Pixel 9 đã được cài lại bản debug, bật lại mạng và mở app sau lượt chạy release.
