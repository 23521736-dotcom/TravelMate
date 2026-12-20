# Khôi phục Home và kiểm tra sau các lần revert

Mốc đích: Home hoàn thiện chức năng trước đợt làm đẹp; luôn có Lịch trình, Bản đồ, Chỗ ở, Chi tiêu và chọn được chuyến đã kết thúc.

## Bảo toàn và cách khôi phục

- Bản sao trước khi sửa: `../TravelMate-recovery-backups/20261215-212632/`, gồm 5.785 file, Git bundle, bản diff, trạng thái Git và manifest SHA-256.
- Bản Home được lấy từ `app/build/home-rollback-backup/app`, đã sao lưu riêng ra ngoài build.
- Phục hồi 17 file nguồn/kiểm thử của nhóm Home. Các file dùng chung đã được đối chiếu trước khi phục hồi.
- Giữ Room phiên bản 7 và migration, các thay đổi Goong/lịch trình/chỗ ở hiện có, cùng xử lý lỗi hồ sơ trong MainViewModel.
- Không xóa dữ liệu ứng dụng, không reset toàn bộ Git, không thay đổi backend đang triển khai hoặc Firestore rules.

## Nội dung phục hồi

- HomeScreen và HomeViewModel: bốn chức năng hai hàng, chọn chuyến đang đi/sắp đi/đã qua; lịch trình, chỗ ở đã lưu, chi tiêu theo chuyến; trạng thái tải/lỗi riêng.
- HomeSummary và Trip: quy tắc ngày kết thúc trọn ngày, lựa chọn chuyến cũ, phân loại tiền tệ và hoạt động tiếp theo.
- MainContainer, Screen, NavGraph, TripDetailScreen: truyền tripId/tab/day/map, giữ trạng thái tab, quay về đúng màn hình sau khi lưu shortlist.
- ProfileStatsViewModel và ProfileScreen: thống kê hồ sơ tách khỏi việc tải dữ liệu Home.
- NotificationRepository và TripReminderWorker: đếm chưa đọc có giới hạn, nhắc chuyến có mã cố định để tránh trùng, công việc nền độc lập việc mở Home.
- Khôi phục 13 unit test HomeSummary và 7 bài kiểm tra giao diện Home.

## Lỗi phát hiện và sửa thêm

- TripRepository trước đây chỉ ghi log khi Firestore lỗi tải chi tiết chuyến: giao diện có thể chờ mãi. Nay trả trạng thái lỗi về UI và giữ nội dung đã tải.
- Bổ sung thông báo lỗi đọc/cache chi tiết chuyến và kiểm tra tripId trước khi tạo truy vấn.
- TripDetailViewModel bắt lỗi luồng đọc để tránh exception thoát ra Main; cho phép khởi động lại listener khi thử lại, hủy dữ liệu/listener cũ khi đổi chuyến.
- Khi không xác minh được thành viên hoặc thành viên không còn JOINED, không giữ quyền sửa đã tải trước đó.
- Khi chưa có nội dung chuyến và tải lỗi, màn hình có thông báo cùng nút Thử lại.
- Thêm bốn kiểm thử hồi quy TripDetail dùng flow nội bộ: lỗi đọc, thử lại listener, đổi chuyến và thu hồi quyền sửa khi tải thành viên lỗi. Không ghi dữ liệu thử lên Firestore.
- Thêm hai kiểm thử điều hướng: truyền tripId/tab/day/map (gồm tripId cần encode), tìm lại và pop về Trip Detail có tham số sau khi lưu chỗ ở.
- Xác định thêm nguyên nhân PERMISSION_DENIED trên thiết bị: hồ sơ DataStore còn tồn tại nhưng `FirebaseAuth.getCurrentUser()` trả null. Đã xác minh bằng getter qua debugger, không sửa dữ liệu tài khoản. Rules đang chạy cho phép tài khoản xác thực, App Check của Firestore là UNENFORCED; một yêu cầu đọc hồ sơ bằng user token mới trả HTTP 200. Không thay rules hoặc cấu hình server.
- Sửa AuthRepository để chỉ trả hồ sơ cache khi UID khớp tài khoản Firebase đang đăng nhập. Chặn kết quả tải hồ sơ/realtime cũ lưu lại sau khi đổi tài khoản hoặc đăng xuất; giữ nguyên cache cho trường hợp còn phiên hợp lệ và mất mạng. Bổ sung bốn unit test cho chính sách phiên.
- Sau cập nhật, thiết bị có hồ sơ cache nhưng đã mất phiên Firebase cần đăng nhập lại trên ứng dụng. Không dùng hồ sơ cache để giả định đã xác thực và tiếp tục gửi truy vấn bị từ chối.

## Kiểm tra

- Bản cuối có sửa phiên: `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest`, `assembleRelease` thành công trong 4 phút 4 giây; release đã chạy R8 và lint vital. Log: `app/build/home-rollback-backup/recovery-session-fix-build.log`.
- JVM bản cuối: 76 bài, 75 đạt, 1 bỏ qua (HotelGatewayLiveTest chỉ chạy khi opt-in), không có failure/error. Bao gồm bốn bài kiểm tra phiên mới.
- Gateway đang triển khai: health trả `configured`, protocol 2; tìm kiếm Hà Nội trả khách sạn và lấy được chi tiết. Chỉ gọi một số request đọc để kiểm tra, không đặt phòng. Kết quả không chứa key: `app/build/home-rollback-backup/gateway-recovery-check.json`.
- Điện thoại Xiaomi: người dùng đã đăng nhập lại thành công; cài cập nhật bản cuối bằng `install -r` và giữ được phiên đăng nhập. Ba lượt mở lạnh còn tiến trình và không có AndroidRuntime crash mới. Home hiện đủ bốn chức năng; tiến trình mới không ghi nhận PERMISSION_DENIED. Tab Lưu trú mở đúng và không báo thiếu đăng nhập/thành viên trong lượt kiểm tra. Bằng chứng: `device-final-cold-starts.json`, `device-final-crashes.log`, `device-final-session-check.json`, `device-final-stays.xml`.
- Trước sửa phiên, cũng đã kiểm tra thực tế Lịch trình/Lưu trú/Chi tiêu mở đúng tab và Bản đồ mở đúng dialog, có chú giải cùng giải thích thiếu tọa độ. Đã mở bộ chọn chuyến; dữ liệu thực tế không có chuyến đã kết thúc hiển thị trong picker nên trường hợp đó được xác minh bằng kiểm thử giao diện với fixture.
- Máy giả lập 4 GB RAM: chạy lại trên APK cuối, 17/17 bài đạt (7 Home UI, 2 điều hướng, 4 Trip Detail, 2 khởi động tài khoản, 1 migration từ phiên bản 2–6 lên 7, 1 bản đồ khi thiếu vị trí). Log `emulator-final-tests.log`. Lượt kiểm tra này không dùng live Goong/Nuitee hoặc dữ liệu tài khoản thật. Không tính lần máy giả lập 2 GB bị hệ điều hành kết thúc do LOW_MEMORY là lỗi Java của app.
- Xiaomi vẫn từ chối cài APK kiểm thử riêng với INSTALL_FAILED_USER_RESTRICTED; không tính 17 bài trên máy giả lập thành kết quả máy thật. Không thao tác tự bỏ chặn trong hệ thống bảo mật của điện thoại.
- Đối chiếu SHA-256 của 15 file bản đồ/chỗ ở/cơ sở dữ liệu/xử lý khởi động với snapshot ban đầu: không có thay đổi ngoài dự kiến.
- APK debug đã copy sang đường dẫn chuẩn `app/build/outputs/apk/debug/app-debug.apk`; SHA-256 khớp APK từ build đã kiểm tra và cài lên điện thoại: `2D15C373EFDAD62B80E361D5932D847237CA4CF11274DDD736E1BC6D536ED4CE`.
- Bản nguồn cuối được sao lưu tại `../TravelMate-recovery-backups/20261215-212632/recovered-final/`, kèm APK và kết quả kiểm tra. Không cần dùng thư mục build làm nơi lưu duy nhất cho mốc khôi phục.

## Hướng dẫn kiểm tra thủ công

1. Mở ứng dụng bằng tài khoản hiện tại: Home có đủ bốn mục; chuyển nền rồi quay lại vẫn sử dụng được.
2. Chọn Đổi chuyến, chọn chuyến đã kết thúc: hiện nhãn ĐÃ KẾT THÚC và xem được lịch trình, chỗ ở, chi tiêu đã lưu.
3. Bấm lần lượt Lịch trình/Bản đồ/Chỗ ở/Chi tiêu từ Home: kiểm tra đúng tên chuyến, tab và ngày; quay lại Home không đổi nhầm chuyến.
4. Trong chỗ ở, tìm khách sạn, xem chi tiết, lưu shortlist rồi quay lại: màn hình chi tiết chuyến và Home cập nhật sau khi tải lại. Shortlist không phải đặt phòng với nhà cung cấp.
5. Đổi giữa hai chuyến có dữ liệu khác nhau: không thấy tiền/chỗ ở/quyền sửa của chuyến trước. Thử tài khoản VIEWER và thành viên đã rời chuyến.
6. Mất mạng hoặc khi Firestore từ chối quyền: không crash, không chờ loading vô hạn; thông báo lỗi khác với danh sách rỗng. Bật mạng rồi Thử lại.
7. Thêm/sửa hoạt động có địa điểm; mở bản đồ một ngày/toàn chuyến, kiểm tra đánh số và chú giải. Chỉ tính đường khi người dùng yêu cầu.
8. Kiểm tra ảnh đại diện, tải nhiều ảnh chuyến đi, QR CCCD và thông báo. Các bước có ghi dữ liệu cần dùng dữ liệu kiểm tra do người dùng chọn.
9. Đăng xuất/đăng nhập tài khoản khác: không giữ nội dung hoặc quyền của tài khoản trước.

## Phạm vi và việc chưa xác minh

Không mở rộng giao diện làm đẹp, không triển khai prebook/payment/book/cancel. Backend và API thật cần được phân biệt với kiểm thử giao diện bằng dữ liệu nội bộ; lỗi quyền Firestore cần xác minh quyền thực tế, không khắc phục bằng cách mở rộng rules tùy tiện.

Chưa tạo/sửa/xóa chuyến, upload ảnh, quét CCCD thật hoặc lưu shortlist mới bằng tài khoản của người dùng chỉ nhằm tạo dữ liệu kiểm tra. Chưa thử phân quyền bằng hai tài khoản thật. Các bước này có trong hướng dẫn nghiệm thu; kết quả kiểm thử tự động không thay thế những thao tác này.
