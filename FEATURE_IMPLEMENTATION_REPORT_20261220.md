# Báo cáo hoàn thiện chức năng TravelMate — 20/12/2026

Kế hoạch thực hiện: [FEATURE_COMPLETENESS_AUDIT_AND_PLAN_20261220.md](FEATURE_COMPLETENESS_AUDIT_AND_PLAN_20261220.md).

Giữ bố cục Home và các thay đổi QA có sẵn; không reset Git. Bản sao mã nguồn trước khi làm nằm tại đường dẫn ghi trong `app/build/feature-implementation-20261220/backup-path.txt`.

## 1. Các phần đã triển khai

| Bước | Kết quả trong mã nguồn |
|---|---|
| 0. Sao lưu | Sao lưu app/src, diff và kế hoạch ra ngoài workspace trước khi sửa. |
| 1. Dữ liệu đúng | Dùng chung chính sách tiền; bỏ tỷ giá tự đặt; sửa chuyến giữ số lẻ và bản nháp; báo thay đổi từ nơi khác; review chờ hết Loading; bỏ đánh giá mẫu và nút nạp seed. |
| 2. Dữ liệu ảnh | Model/repository ảnh, metadata Firestore, adapter galleryUrls cũ; ID ổn định; trạng thái UPLOADING/READY/DELETE_PENDING. |
| 3. Thư viện chung | Hồ sơ → Thư viện ảnh; tất cả ảnh/album; lọc chuyến; viewer vuốt/zoom/thông tin/chú thích; dùng chung với tab Ảnh trong chuyến. |
| 4. Quản lý ảnh | Chọn nhiều, upload có thumbnail và hàng chờ theo tài khoản; xác nhận xóa, kết quả từng phần, thử lại; tải về/chia sẻ; dọn file khi xóa chuyến/review/đổi ảnh. |
| 5. Chỗ ở/chi tiêu | Mở/sửa shortlist đã lưu; cảnh báo trùng/ngoài chuyến. Mở khoản chi để sửa/xóa; xem tất cả theo tháng, chuyến/cá nhân, loại tiền, hạng mục và nội dung; hiển thị thêm theo nhóm 50. |
| 6. Khám phá/lịch trình | Lịch sử tìm kiếm thật; sửa review, giữ nháp và tổng giới hạn ảnh; resolve yêu thích theo ID/phân trang; xác nhận xóa hoạt động; giờ cố định/linh hoạt cho tối ưu; mô tả thời tiết đúng khả năng dữ liệu. |
| 7. Dùng hằng ngày | Thông báo có lọc/xóa/phân trang/đích điều hướng; AI làm mới context tiền và thử lại tin lỗi; giới hạn nút nổi; màn trạng thái đồng bộ; version BuildConfig; ngôn ngữ chỉ đọc và mô tả dịch vụ đúng stack. |
| 8. Kiểm thử | Hoàn tất: debug/release build đạt, 35/35 ca giả lập đạt; JVM 88 đạt/1 bỏ qua. Bản R8 sau sửa WorkManager đã vào màn chính, không có crash app trong lượt smoke. |

## 2. Cách thư viện ảnh hoạt động

- Firestore giữ metadata tại `trips/{tripId}/photos/{photoId}`. File JPEG và thumbnail nằm trong Supabase Storage theo namespace chuyến đi.
- Ảnh gốc trên điện thoại chỉ được đọc khi người dùng chọn qua Photo Picker. Xóa trong app không xóa ảnh gốc trên máy.
- `galleryUrls` được giữ tương thích. Metadata ảnh cũ không tự gán ngày/người tải; ID ổn định để đọc/chuyển lại không tạo ảnh trùng.
- Album được kiểm tra với tư cách thành viên hiện tại trên máy chủ. Listener quyền loại dữ liệu khỏi màn khi mất quyền. Mở riêng album một chuyến chỉ tải thông tin chuyến đó.
- Mỗi lượt chỉ đọc metadata tối đa 3 album, mỗi album tối đa 40 metadata/trang; tối đa 3 yêu cầu đồng thời. Adapter ảnh cũ có thể bổ sung tối đa một nhóm ảnh cũ vào trang metadata cuối. Lưới ưu tiên thumbnail và chỉ tải hình theo vùng hiển thị.
- Danh sách là các trang đã tải; “Chọn tất cả đã tải” chỉ chọn các ảnh đã tải mà người dùng được sửa.
- Photo Picker giới hạn 30 ảnh/lượt. URI và ID/path ổn định được lưu trong hàng chờ trước khi đọc file. Mở thư viện có thể thử lại hoặc bỏ mục lỗi; không phải worker sao lưu nền toàn bộ điện thoại.
- Xóa ghi ý định trước, dọn file đã xác định thuộc namespace chuyến, rồi gỡ metadata/URL. File còn được ảnh bìa hoặc hoạt động của chính chuyến sử dụng được giữ.
- URL bên ngoài hoặc ảnh cũ không xác định thuộc namespace chuyến chỉ được gỡ khỏi album; không tự xóa file chưa xác lập quyền sở hữu.
- Xóa chuyến dọn ảnh, metadata, stays, expense, log, thành viên/chỉ mục và namespace file. Tác vụ thử lại dùng chung hàm dọn dữ liệu này.

Thành phần chính: `MediaPhoto`, `MediaRepository`, `FirestoreMediaRepository`, `MediaUploadStore`, `PhotoLibraryViewModel`, `PhotoLibraryScreen`, `MediaViewerDialog`, `MediaFileExporter`.

## 3. Lỗi phát hiện và sửa trong đợt này

1. Ô tiền chỉ nhận chữ số làm nhập 12.5 thành 125: chấp nhận dấu chấm/phẩy và dùng bàn phím thập phân; thêm kiểm thử qua UI.
2. Query ảnh dùng createdAt giảm dần nhưng ID tăng dần yêu cầu composite index: sửa cùng chiều giảm dần để dùng index sẵn có; đã thấy ảnh sau cài bản sửa.
3. Hàng nút viewer nằm ngoài cửa sổ trên giả lập: đưa thao tác lên thanh cố định phía trên và giới hạn dòng chú thích/tên chuyến; kiểm thử nút nhìn thấy được và xóa ảnh cuối đang xem.
4. Đổi ảnh có thể đọc nhầm URL mới khi dọn ảnh cũ: giữ URL cũ trước khi ghi, xử lý lỗi upload/lưu và giải phóng trạng thái bận.
5. Lượt tải yêu thích cũ có thể ghi đè danh sách mới: hủy job và chặn kết quả đến trễ bằng thế hệ tải.
6. Worker xóa chuyến chưa biết metadata/stays mới: dùng cùng hàm xóa với repository; lọc hàng chờ theo tài khoản đang hoạt động.
7. Lỗi xóa review không xuất hiện khi danh sách còn dữ liệu: thêm phản hồi lỗi, giới hạn chờ và chặn bấm trùng; xóa bản ghi Room khi máy chủ xóa thành công.

## 4. Kết quả kiểm thử thực tế

APK debug bàn giao có đúng SHA-256 của APK đã chạy 35 kiểm thử. Sau lượt này chỉ bổ sung quy tắc R8 và sửa một khoảng trắng cuối dòng; không đổi logic Kotlin. Bản release được build và chạy lại riêng sau sửa R8.

| Nhóm | Kết quả | Bằng chứng |
|---|---|---|
| Build | Debug và release có R8 build thành công. | `feature-build-final.log` |
| JVM | 89 ca: 88 đạt, 0 thất bại/lỗi, 1 ca dịch vụ live bỏ qua theo cấu hình. | `jvm-final-summary.json` |
| Giả lập | 35/35 đạt; gồm Home/navigation, lịch trình, thông báo, khởi động, migration, gallery, EXIF, tiền và review. | `all-instrumentation-final.log` |
| Phân trang lớn | Fixture 500 ảnh/20 chuyến: lượt đầu gọi 3 album, lượt sau thêm 3 album khác, không tải cả tập ngay. | Kiểm thử PhotoLibraryRegressionTest |
| Upload thật | 2/2 + 1/1 + 1/1 ảnh qua Photo Picker; thư viện hiện đúng 4 ảnh/3 chuyến, gồm album schema cũ. | `gallery-load-debug.png` và XML QA |
| Viewer | Mở ảnh/thông tin, lưu chú thích; các nút hiện trong cửa sổ; kiểm thử xóa ảnh cuối đang xem đạt. | `seven-viewer-fixed.png`, `final-gallery-viewer.png`, suite 35 ca |
| Tải/chia sẻ | Lưu được JPEG 9.682 byte; mở đúng sharesheet Android và đóng lại, không gửi ra ngoài. | `QA_EXPORT_20261220.jpg`, `share-final-wait-*.xml` |
| Hủy/xóa ảnh | Hủy xóa 4 ảnh giữ nguyên server. Xóa thật 4/4; ảnh còn làm bìa được giữ; ảnh gốc trên máy không bị xóa. | `real-delete-*`, `storage-after-bulk-delete.json` |
| Mất mạng/process | Upload offline báo 0/1 và giữ hàng chờ. Tắt/mở app, bật mạng, thấy lại 1 mục; retry thành công 1/1, server chỉ có 1 ảnh. | `final-offline-*`, `retry-restored-queue-*`, `retry-upload-complete.xml` |
| Chi tiêu | Tạo 12.5 USD rồi sửa 10.25 USD trên cùng ID; ngân sách còn lại cập nhật 88 → 90.25 USD. | `expense-live-*`, `edit-live-expense-*`, đối chiếu Firestore |
| Shortlist | Sửa ghi chú, cùng ID và trạng thái shortlist được giữ trong Firestore. | `stay-*` và đối chiếu server |
| Thông báo | Thông báo QA đánh dấu đã đọc khi mở; nút mở đúng chuyến; chọn/xóa đúng 1 thông báo, server trả 404. | `notice-*` |
| Đồng bộ/giao diện | Màn trạng thái hiển thị 0 thao tác/0 ảnh chờ; thử giao diện tối và khôi phục chế độ sáng ban đầu. | `sync-status-live.png`, `sync-status-dark.png` |
| Dọn dữ liệu | Xóa 3 chuyến QA qua UI. Root/chỉ mục 404, photos/stays/members/logs/expenses không còn; cả 10 URL ảnh/thumbnail đã mất. Home/Chi tiêu không còn QA. | `cleanup-verification.json`, `cleanup-home-final.xml`, `cleanup-expenses-final.xml` |
| R8 runtime | Đạt: bản minified vào màn chính, hiển thị các mục điều hướng, tiến trình còn chạy, 0 crash app. Đây là smoke offline/cache, ký debug chỉ để QA giữ phiên hiện có. | `release-r8-fix-build.log`, `release-fixed-smoke.json` |

Đã dọn ba file ảnh thử trong MediaStore/Downloads trên giả lập. Không xóa/chỉnh sửa chuyến, chi tiêu hay ảnh gốc của người dùng. Không đăng review công khai, không gửi ảnh/tin nhắn ra ứng dụng khác.

Bằng chứng nằm trong `app/build/feature-implementation-20261220/` (thư mục build). XML có dữ liệu tài khoản chỉ dùng tại workspace, không đưa nguyên nội dung vào báo cáo công khai.

Lỗi R8 phát hiện ở lượt smoke đầu là `NoSuchMethodException: androidx.work.impl.WorkDatabase_Impl.<init>()`. Room 2.6.1 đang dùng chỉ giữ tên lớp; đã thêm quy tắc giữ constructor không tham số cho các lớp kế thừa RoomDatabase, bao gồm database ứng dụng và WorkManager. Đã build lại thành công và chạy bản R8 sau sửa. Giữ tối ưu R8 và các phiên bản thư viện hiện có. Đối chiếu [bản sửa chính thức của AndroidX](https://android.googlesource.com/platform/frameworks/support/+/e4765e38e27a3f4d86188b996df97a52403dff46%5E%21/).

## APK bàn giao

- Bản debug: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk), đã cài lại trên giả lập và bật lại mạng.
- Bản release unsigned ở `app/build/outputs/apk/release/app-release-unsigned.apk`; APK release ký debug dùng riêng cho smoke trong thư mục QA.
- SHA-256: `E007B427C46451D6F0C47B3E75BBA228738DE2EDD9E083E6C5DFAF9839CAB6BC`.
- Có bản sao APK ngoài project, đường dẫn trong `app/build/feature-implementation-20261220/apk-delivery.json`.

## 5. Hướng dẫn tự kiểm tra qua ứng dụng

### Thư viện ảnh

1. Hồ sơ → cuộn tới Thư viện ảnh. Thử Tất cả ảnh/Album theo chuyến và lọc từng chuyến.
2. Thêm ảnh → chọn album → chọn 2–3 ảnh; xem tiến trình và số thành công/tổng. Đóng/mở app để kiểm tra không trùng.
3. Mở ảnh → vuốt, chạm hai lần, zoom hai ngón; xem thông tin/chú thích, lưu rồi mở lại. Các nút tải/chia sẻ/xóa phải thấy được.
4. Tải về → chọn vị trí/tên file trong hộp thoại hệ thống. Chia sẻ chỉ mở hộp chọn ứng dụng; tự chọn nơi gửi.
5. Chọn nhiều → Chọn tất cả đã tải → Xóa → Hủy: dữ liệu giữ nguyên. Xóa thật: album/library cập nhật, mở lại không tái sinh ảnh.
6. Mất mạng giữa upload rồi mở lại: thấy hàng chờ và thử lại. URI hết quyền phải báo chọn lại/bỏ mục lỗi.
7. Chuyến → tab Ảnh: cùng cơ chế thư viện nhưng theo chuyến. Vai trò chỉ xem không được upload/xóa/chú thích.

### Chi tiêu và sửa chuyến

1. Tạo 12.50 USD và 1000 VND: mỗi loại tiền hiển thị riêng, không quy đổi tự đặt.
2. Bấm khoản USD → sửa thành 10.25 → mở lại: còn số lẻ và không tạo bản ghi thứ hai. Thử xóa/Hủy rồi xóa thật.
3. Chi tiêu → Xem tất cả: đổi tháng và lọc chuyến/cá nhân, tiền, hạng mục, nội dung; nhiều khoản có nút xem thêm.
4. Vượt ngân sách vẫn thêm được khoản chi. Thông báo ngân sách tháng mở Chi tiêu tổng; thông báo chuyến mở đúng chuyến.
5. Sửa chuyến có ngân sách 100.5: giữ số lẻ. Nhập rồi Back phải hỏi bỏ thay đổi. Rút ngắn chuyến có hoạt động/chỗ ở phải cảnh báo trước khi lưu.

### Chỗ ở và các luồng còn lại

1. Mở shortlist đã lưu → sửa ghi chú/khách/phòng/ngày → lưu → mở lại. Không có xác nhận đặt phòng từ nhà cung cấp.
2. Tìm khách sạn → chi tiết → Back: giữ truy vấn/bộ lọc/kết quả đã tải nếu điều kiện không đổi.
3. Tìm địa điểm, mở kết quả rồi xem lịch sử: tìm lại, xóa từng mục/tất cả. Chỉ mở lịch sử không gọi tìm kiếm mạng.
4. Viết/sửa review và xoay máy khi nhập; chọn ảnh nhiều đợt, tổng không quá 10. Phân biệt đang tải, lỗi và chưa có đánh giá.
5. Mở yêu thích khi chưa có trong danh sách khám phá: tải theo ID hoặc báo lỗi tải rõ, không giả rỗng.
6. Thông báo: lọc chưa đọc/loại, đọc/xóa xác nhận, tải thêm và kiểm tra đích mở.
7. Cài đặt → Trạng thái đồng bộ: xem hàng chờ theo tài khoản, worker và Yêu cầu đồng bộ lại; hàng chờ ảnh mở thư viện xử lý riêng.
8. Thêm chi tiêu rồi hỏi AI; thử lại tin lỗi không nhân đôi, nút nổi không kéo ra ngoài màn hình.

## 6. Giới hạn và phần để sau

- Chỗ ở vẫn là shortlist; chưa làm prebook/payment/book/cancel, tự ghi nhận xác nhận đặt phòng hoặc gắn chi phí đặt phòng giả.
- Chưa làm thùng rác ảnh, sửa/cắt/lọc hình, video, album tự do, sao lưu mọi ảnh trên điện thoại, xuất báo cáo chi tiêu, lịch sử chat bền vững hay thông báo hệ thống mới.
- Không thêm offline sync cho stays/gallery. Ảnh có hàng chờ thao tác riêng và cần mạng cho metadata; không hứa đọc toàn thư viện offline.
- App/repository kiểm tra vai trò và theo dõi mất quyền. Rules Firestore đang triển khai vẫn cho tài khoản đăng nhập truy cập rộng; đợt này chưa thay rules toàn dự án. Đây chưa phải phân quyền server hoàn chỉnh cho phát hành công khai.
- Ca 500 ảnh/20 chuyến dùng fixture để đo số lần gọi repository, không upload 500 ảnh thật hoặc suy ra băng thông/số đọc Firestore thực tế.
- QR CCCD/camera, thiết bị vật lý, hai tài khoản trên hai máy, HEIC từng hãng, cử chỉ zoom hai ngón và gửi chia sẻ ra ứng dụng ngoài cần kiểm tra riêng. Chưa gọi dịch vụ AI thật hoặc đăng/xóa review công khai trong lượt QA này; review submit được kiểm tra bằng repository mô phỏng.
- QA có proxy HTTPS và user CA chỉ được cho phép trong debug. Release giữ cấu hình tin cậy mặc định; không lấy mạng debug để khẳng định mạng release trong mọi môi trường.




