# Báo cáo tổng hợp tích hợp Goong vào TravelMate

Ngày thực hiện: 15/12/2026. Phạm vi: bản đồ, địa điểm, Stays và định tuyến/tối ưu lịch trình liên quan.

## 1. Từ yêu cầu ban đầu đến triển khai

1. Rà soát Explore, tạo chuyến đi, chi tiết địa điểm, Stays và lịch trình; xác định các chỗ đang dùng Geoapify, ảnh tĩnh hoặc UI chờ nối.
2. Đối chiếu chín dịch vụ trong bảng giá tài khoản; tách REST API với Map Tiles và chi phí Map Loads.
3. Chuẩn bị cấu hình khi chưa có key: mặc định tắt, chặn request trước mạng, giữ nguồn tìm kiếm cũ.
4. Thêm domain model/repository, lớp REST, mapper, cache có giới hạn và bộ đếm trong phiên.
5. Nối tìm kiếm/chọn địa điểm; dừng gọi ảnh cho từng gợi ý; giữ ID cũ tương thích.
6. Thêm bản đồ MapLibre dùng Goong, marker Nuitee, định vị Android, địa chỉ xuất phát, Direction, Matrix và ảnh tuyến.
7. Thêm luồng tối ưu lịch trình: xác định vị trí, kiểm tra vị trí, tính phương án, xem trước, xác nhận lưu.
8. Rà soát UI thiếu cấu hình, lỗi, loading, timeout, quyền vị trí, dữ liệu thiếu tọa độ, hủy tác vụ và thông báo lưu thành công.
9. Cấu hình hai key người dùng cung cấp đúng loại, bật Goong và kiểm tra dịch vụ thật.
10. Điều chỉnh theo thực nghiệm: Trip V2 xử lý được 3 điểm và 10 điểm; giới hạn sản phẩm đổi từ đúng 10 sang 3–10 điểm. Tài liệu công khai có ghi tối thiểu 10 nên không dùng riêng tài liệu để kết luận khả năng thực tế.
11. Tự đối chiếu mã công khai của Dashboard Goong: `GEOCODE_V2` liên kết tài liệu Geocode V2; `STATIC_MAP_V2` liên kết `/staticmap/route`. Bổ sung tra cứu theo place_id vào luồng chọn điểm đến và kiểm tra HTTP thật thành công.

## 2. Cấu hình hiện tại

- `local.properties`: `GOONG_ENABLED=true`, có REST API key và Map Tiles key đúng loại.
- Key đầu trong ảnh tài khoản là Map Tiles; key thứ hai là REST API. Báo cáo không chứa giá trị key.
- `local.properties` đã được Git ignore; không cần đưa key vào Kotlin hoặc deploy Cloud Function để gọi Goong.
- BuildConfig là cấu hình lúc build: cần Sync/rebuild/cài APK mới sau khi thay key hoặc cờ bật/tắt.
- Goong REST được gọi trực tiếp từ Android; không cần Firebase Blaze cho luồng này.
- Nuitee vẫn đi qua `nuitee-gateway` của Supabase. Firestore vẫn lưu dữ liệu chuyến đi/shortlist theo luồng hiện có.

## 3. Cấu trúc code và trách nhiệm

```mermaid
flowchart TD
    UI[Compose: Explore, tạo chuyến đi, bản đồ, Stays, tối ưu] --> VM[ViewModel / StateFlow]
    VM --> DOMAIN[Domain models và repository interfaces]
    DATA[Data repository implementations] --> DOMAIN
    DI[Hilt bindings/providers] --> DATA
    DATA --> CACHE[Cache / kiểm tra response / chuẩn hóa lỗi]
    CACHE --> REST[Retrofit + OkHttp riêng cho Goong]
    REST --> GOONG[Goong REST]
    UI --> MAP[MapLibre Android]
    MAP --> TILES[Goong Map Tiles]
    DATA --> ROOM[Room: snapshot địa điểm được chọn]
    DATA --> FIRESTORE[Firestore: transaction lưu tối ưu]
```

| Lớp | File/nhóm chính | Trách nhiệm |
| --- | --- | --- |
| Domain | `domain/model/MapPlace.kt`, `TripOptimizationPolicy.kt`, `MapServiceException.kt` | Tọa độ, tuyến, kết quả tối ưu, giới hạn sản phẩm, lỗi dùng chung |
| Domain | `domain/repository/MapRepositories.kt`, `DeviceLocationProvider.kt` | Hợp đồng tìm địa điểm, geocoding, định tuyến và vị trí thiết bị |
| Data | `data/remote/goong/GoongApiService.kt` | Khai báo các endpoint đã đối chiếu |
| Data | `GoongRequestInterceptor`, `GoongConfig`, `GoongFailure` | Gắn key, giới hạn host HTTPS, chặn cấu hình thiếu, chuyển lỗi HTTP/network thành lỗi domain |
| Data | `GoongResponseMapper`, `GoongRequestStore`, `GoongUsage` | Kiểm tra response, map dữ liệu, cache, đếm request |
| Data | `GoongPlaceRepository`, `GoongRoutingRepository`, `PlaceSearchRepositoryImpl` | Chọn nguồn, tra cứu/tính tuyến; UI không gọi Retrofit trực tiếp |
| Data | `AndroidDeviceLocationProvider` | Đọc vị trí Android theo thao tác, xin quyền ở UI, timeout/hủy listener |
| DI | `GoongModule` | Cấp client riêng và ánh xạ implementation sang domain interface |
| Presentation | `MapToolsViewModel`, `TripOptimizationViewModel` | Trạng thái tác vụ, lỗi, preview và xác nhận |
| Presentation | `GoongMap`, `MapToolsDialog`, `TripOptimizationDialog`, `MapFeatureNotice` | Vẽ bản đồ và các trạng thái người dùng |

Các thay đổi áp dụng clean architecture ở mức package của dự án hiện có; không tạo thêm các module/lớp trung gian khi chưa cần. ViewModel công cụ bản đồ phụ thuộc domain interface, bao gồm vị trí Android. Lỗi Retrofit được xử lý ở data, không đưa kiểu HttpException vào UI.

## 4. Kết quả kiểm tra Goong thật bằng key đã cấp

| Dịch vụ | Endpoint / kiểm tra | Kết quả trực tiếp |
| --- | --- | --- |
| Autocomplete V2 | `/v2/place/autocomplete`, tìm Hồ Hoàn Kiếm | HTTP 200, status OK, 3 gợi ý theo limit của probe |
| Place Detail V2 | `/v2/place/detail`, dùng ID từ gợi ý | HTTP 200, status OK; có name/address/geometry |
| Forward Geocode V2 | `/v2/geocode?address=...` | HTTP 200, status OK, có place_id và lat/lng |
| Reverse Geocode V2 | `/v2/geocode?latlng=...` | HTTP 200, status OK, có kết quả địa chỉ |
| Geo location / GEOCODE_V2 | `/v2/geocode?place_id=...`, đối chiếu liên kết trong Dashboard | HTTP 200, status OK, một kết quả có tọa độ; đã nối vào bước chọn điểm đến |
| Direction V2 | `/v2/direction`, ô tô | HTTP 200, một tuyến, có legs và polyline |
| Distance Matrix V2 | `/v2/distancematrix`, một gốc/hai đích | HTTP 200, có rows/elements |
| Trip V2 | `/v2/trip`, thử 10 điểm | HTTP 200, code Ok, 10 waypoint, thứ tự hợp lệ |
| Trip V2 | `/v2/trip`, thử 3 điểm | HTTP 200, code Ok, 3 waypoint |
| Static Map | `/staticmap/route` | HTTP 200, image/png, ảnh 26.418 byte trong probe 400×300 |
| Map Tiles | Style, source TileJSON và một vector tile | Cả ba HTTP 200; tile có dữ liệu |

Các probe trên thực hiện 10 REST request (gồm hai kích thước Trip và tra cứu place_id) và 3 request tài nguyên bản đồ, không bao gồm request phát sinh khi chạy kiểm tra Android. Không tự chạy lại toàn bộ probe khi app khởi động. Không có phiên truy cập Dashboard billing nên không xác nhận số USD thực tế đã trừ.

Dashboard công khai ánh xạ `STATIC_MAP_V2` đến hướng dẫn endpoint không có `/v2`; đây là endpoint đã xác thực. `GEOCODE_V2` được ánh xạ đến hướng dẫn có ba chế độ: address, latlng và place_id. Chức năng vị trí Android độc lập với tra cứu địa điểm theo ID; không gửi dữ liệu GPS/Wi-Fi đến một endpoint geolocation phỏng đoán.

## 5. Cách các màn hình hoạt động

| Màn hình | Luồng chính |
| --- | --- |
| Explore | Lọc dữ liệu cục bộ trước, chờ 500 ms rồi autocomplete với từ khóa từ 3 ký tự; mở một kết quả mới lấy detail |
| Tạo chuyến đi | Cùng nguồn tìm kiếm; chọn gợi ý dùng geocode theo place_id để resolve tọa độ xong mới tiếp tục; đổi từ khóa xóa lựa chọn cũ |
| Chi tiết địa điểm | Snapshot Room còn mới được dùng lại; bản đồ trong ứng dụng có công cụ điểm xuất phát và đường đi |
| Tìm chỗ ở | Nuitee trả danh sách; chuyển List/Map dùng lại danh sách đó; marker chỉ dùng tọa độ hợp lệ |
| So sánh chỗ ở | Người dùng chọn gốc, bấm so sánh mới gọi Matrix cho tối đa 10 kết quả |
| Chi tiết chỗ ở | Hiện dữ liệu Nuitee; nút bản đồ chỉ khả dụng khi có tọa độ |
| Công cụ bản đồ | GPS hoặc địa chỉ/điểm được xác nhận → Direction; sau đó có thể tải ảnh tuyến riêng |
| Lịch trình | Ngày có 3–10 hoạt động → xác định/kiểm tra vị trí → Trip → preview → áp dụng |

Goong không thay thế nguồn ảnh/đánh giá khách sạn Nuitee hoặc nguồn điểm tham quan lân cận đang có. Địa điểm chưa có đánh giá hiển thị thông báo thay cho điểm số giả.

## 6. Chỉ gọi API khi cần

- Không gọi Goong chỉ do mở app, tạo repository hoặc vẽ lại Compose.
- Autocomplete: 500 ms, tối thiểu 3 ký tự; hủy tìm kiếm cũ khi đổi truy vấn.
- Một truy vấn chọn một nguồn trước khi gửi; lỗi Goong không tự gọi thêm Geoapify cho cùng truy vấn.
- Không gọi Detail/ảnh cho toàn bộ gợi ý. Detail chỉ cho lựa chọn thực tế.
- Cache request trong RAM tối đa 128 mục: autocomplete/geocode 10 phút, detail 30 phút, route/matrix/trip 15 phút.
- Snapshot địa điểm Goong đã chọn trong Room còn mới 30 phút được dùng lại, kể cả sau khi khởi động lại app; nếu mạng lỗi có thể trả snapshot cũ.
- Request đồng thời trùng nhau được gộp; response lỗi hoặc sai cấu trúc không ghi vào cache.
- Kéo/zoom bản đồ không gọi reverse geocode, Direction, Matrix hoặc Trip.
- Matrix một gốc/tối đa 10 đích; không tạo ma trận N×N ngoài ý muốn.
- Trip 3–10 điểm, không tự thêm điểm hoặc tự chạy khi mở lịch trình.
- Ảnh tuyến chỉ tải bằng nút riêng, giữ trong phiên; không dùng disk cache cho ảnh này.
- HTTP client không tự retry kết nối hoặc đi theo redirect; tải lại bản đồ do người dùng bấm có thể phát sinh Map Load mới.
- Bộ đếm trong phiên không phải hóa đơn hoặc hard cap ngân sách toàn tài khoản. Chưa có tích hợp API billing của Goong.

## 7. Lưu dữ liệu và tương thích

- ID Goong có namespace `goong_`; ID Geoapify/Nuitee cũ giữ nguyên.
- `TripActivity.latitude/longitude` là trường optional. Room itinerary dùng JSON converter nên không thêm cột hoặc xóa database.
- Không tạo rating, review hoặc ảnh khách sạn giả để điền trường Goong thiếu.
- Lưu tối ưu dùng Firestore transaction: kiểm tra người dùng/quyền, so sánh ngày hiện tại với snapshot ban đầu, chỉ cập nhật itinerary.
- Phương án làm đổi vị trí hoạt động có giờ cố định bị chặn. Không tự điều chỉnh giờ hoạt động.
- Transaction tối ưu cần mạng; các chức năng cache không tương đương bản đồ/tuyến offline hoàn toàn.
- Stays hiện lưu shortlist. Prebook/payment/book/cancel không nằm trong phần đã thực hiện.

## 8. Nghiệm thu và báo cáo kiểm tra

Kết quả lần kiểm tra cuối ngày 15/12/2026:

| Kiểm tra | Kết quả |
| --- | --- |
| Unit test debug | 31 test, 0 failure, 0 error |
| Build debug | Thành công, `app/build/outputs/apk/debug/app-debug.apk` |
| Build APK instrumentation | Thành công, `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` |
| Build release, R8 và shrink resources | Thành công, APK unsigned ở `app/build/outputs/apk/release/app-release-unsigned.apk` |
| HTTP thật từ máy phát triển | Các endpoint và tài nguyên bản đồ trong mục 4 trả thành công |
| Instrumentation live trên Android emulator | Đạt 2/2 test: REST/cache và tải style sau khi tạo lại Activity, 18,219 giây |
| Hiển thị nền bản đồ | Đã thấy dữ liệu đường/sông/hồ trên màn hình chẩn đoán; nhãn/marker chưa đạt nghiệm thu trên emulator |

Lệnh kiểm tra: `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease`. Build cuối hoàn thành thành công trong 4 phút 45 giây. APK release chưa ký để phát hành.

Đã sửa lỗi build release do main import App Check Debug chỉ có trong debug: cấu hình App Check chuyển sang source set tương ứng (Debug provider trong debug, Play Integrity trong release). Debug tắt minify để tránh lỗi method boundary khi chạy instrumentation; release vẫn bật R8 và shrink resources.

Emulator Pixel 9 dùng image Android 17 preview, trang nhớ 16 KB. Ở cấu hình RAM 2 GB, Android ghi nhận tiến trình bị dừng với lý do `LOW_MEMORY`. Khởi động lại emulator với RAM 4 GB thì màn hình chẩn đoán chạy được. Nguyên nhân HTTPS được xác định bằng chuỗi chứng chỉ thật: Avast Web/Mail Shield trên máy phát triển thay chứng chỉ Goong bằng chứng chỉ do CA cục bộ ký; Windows tin cậy CA này nhưng Android chưa tin cậy.

Đã cài CA Avast cục bộ vào emulator kiểm thử và thêm `debug_network_security_config.xml` riêng source set debug: miền `goong.io` và subdomain chấp nhận system CA cùng user CA; vẫn cấm cleartext và kiểm tra HTTPS. Không đóng gói CA của máy vào repository/APK. Release không có cấu hình này; đã kiểm tra merged manifest release không chứa networkSecurityConfig hay Activity chẩn đoán. Không dùng trust-all hoặc tắt hostname verification. Sau thay đổi, toàn bộ nhóm REST/cache live và tải style/tạo lại Activity đã đạt trên Android. Nhóm REST gồm autocomplete, detail, geocode theo ID, forward/reverse, direction, matrix, trip và static map.

Log lỗi ban đầu đã lọc thông tin nhạy cảm: `app/build/reports/goong/emulator-network-verification.txt`. Kết quả live: `app/build/reports/goong/live-instrumentation.txt`, dòng `OK (2 tests)`. Ảnh nền bản đồ thực tế: `app/build/reports/goong/map-rendered.png`. Ảnh `map-live-passed.png` chụp ngay sau callback style chỉ có nền trống, không dùng làm bằng chứng tile đã render. Các artifact trong `app/build` có thể mất khi clean.

Quan sát ảnh thực tế phát hiện nền bản đồ đã render nhưng nhãn và marker chưa hiển thị trên emulator dùng GPU software. Có báo cáo tương tự ở MapLibre 11.8.0+ với OpenGL emulator: https://github.com/maplibre/maplibre-native/issues/3648 . Đây là bằng chứng tham khảo, chưa khẳng định cùng nguyên nhân cho Goong. Đã thử lại với GPU host (NVIDIA RTX 4060, OpenGL ES 3.1); callback style tới nhưng ảnh chụp vẫn giữ splash nên chưa dùng lượt đó để xác nhận hiển thị hoặc phủ định lỗi marker. Chưa thay renderer/phiên bản SDK hoặc đánh dấu toàn bộ giao diện bản đồ là đạt chỉ để vượt bài kiểm tra emulator. Cần tiếp tục nghiệm thu marker, nhãn và thao tác chọn điểm trên thiết bị có renderer hoạt động đầy đủ.

Bộ test live chỉ chạy khi truyền `goongLive=true`; không tự tiêu thụ quota trong chạy test mặc định. Activity chẩn đoán nằm riêng trong debug, không có trong release. Nút kiểm tra REST hoặc extra `runApi=true` mới chạy nhóm request kiểm tra; mở activity có bản đồ vẫn có thể phát sinh request tài nguyên bản đồ. Test tải style không xác nhận pixel của nhãn/marker hoặc toàn bộ luồng màn hình sản phẩm.

Luồng tối ưu có thao tác ghi dữ liệu cần kiểm tra với chuyến đi thử nghiệm và tài khoản thành viên thật. Không tạo booking thật hoặc thay đổi chuyến đi của người dùng chỉ để kiểm tra key.

## 9. Hướng dẫn kiểm tra thủ công

1. Cài APK mới; không dùng APK build trước khi cấu hình key. Mở Explore, tìm tên điểm đến Việt Nam, chọn và kiểm tra địa chỉ/tọa độ.
2. Tạo chuyến đi thử: đổi từ khóa liên tục, chọn một kết quả và đợi resolve. Xác nhận địa điểm mới được lưu đúng.
3. Chi tiết địa điểm → bản đồ: xác minh nền bản đồ, marker, kéo/zoom, đóng/mở và xoay máy.
4. Nhập địa chỉ xuất phát rồi bấm tìm. Nhấn giữ để chọn nháp: chỉ khi xác nhận mới reverse geocode.
5. Bấm xem đường đi: có tuyến, km/phút. Bấm ảnh tuyến: có ảnh. Đổi gốc phải bỏ kết quả/ảnh cũ.
6. Stays: chuyển List/Map không tìm Nuitee lại; chọn marker mở đúng khách sạn. Thiếu tọa độ phải có giải thích.
7. So sánh: chọn gốc rồi bấm, kiểm tra kết quả tăng dần theo thời gian, có xử lý điểm không có tuyến.
8. Tối ưu: dùng ngày 3–10 hoạt động có địa chỉ rõ ràng. Kiểm tra các vị trí trước khi xác nhận. Đóng preview không lưu; bấm áp dụng mới lưu. Hoạt động có giờ cố định không được tự chuyển vị trí.
9. Từ chối quyền vị trí, bật lại trong cài đặt, tắt GPS, ngắt mạng: app có hướng dẫn/timeout/lỗi và không crash.
10. Đổi một hoạt động bằng thiết bị khác trước khi áp dụng tối ưu: transaction phải từ chối snapshot cũ. Kiểm tra quyền OWNER/EDITOR/VIEWER.
11. Đối chiếu sử dụng trong Dashboard Goong. Chỉ chạy test live khi cần; SDK map có request tài nguyên riêng ngoài bộ đếm REST.
12. Nếu gặp lỗi chứng chỉ giống emulator kiểm tra: thử máy thật/mạng khác, kiểm tra ngày giờ thiết bị và chuỗi CA của proxy/VPN đang dùng. Giữ xác thực HTTPS; không dùng cách bỏ kiểm tra chứng chỉ trong code sản phẩm.

## 10. Các mục chưa thể nghiệm thu đầy đủ

- Geo location đã được đối chiếu theo liên kết `GEOCODE_V2` của Dashboard và truy vấn place_id thành công. Việc đối chiếu loại phí/số dư thực tế vẫn dựa vào tài khoản Goong.
- Billing: chưa đọc được số dư/quota thực từ Dashboard, chưa có giới hạn USD tập trung.
- Booking thật: chưa triển khai theo phạm vi đã thống nhất.
- Phản hồi từ một vùng/khách sạn không chứng minh dữ liệu đầy đủ cho mọi địa điểm. Giữ xử lý thiếu dữ liệu và không có tuyến.
- Kiểm tra Firestore transaction/phân quyền cần môi trường đăng nhập và chuyến đi thử nghiệm.

## 11. Tài liệu đối chiếu

- https://help.goong.io/kb/rest-api-v2/
- https://help.goong.io/kb/rest-api-v2/trip-rest-api-v2/trip-v2/
- https://help.goong.io/kb/rest-api/static-map-static-map/staticmap-ban-do-tinh/
- https://maplibre.org/maplibre-native/android/examples/getting-started/
- Liên kết sản phẩm công khai của Dashboard: `https://account.goong.io/assets/pricing-JlerIpj4.js` (tên asset có thể đổi khi Goong triển khai phiên bản mới).
- Checklist chi tiết và lịch sử triển khai: [GOONG_INTEGRATION_SETUP.md](GOONG_INTEGRATION_SETUP.md).
