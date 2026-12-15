# Goong integration: progress and manual verification

> Cập nhật sau khi có key: Goong đã được bật và các REST/Map Tiles đã qua probe HTTP thật. Trip hỗ trợ 3–10 điểm trong app sau khi kiểm tra thực tế 3 và 10 điểm. Các ghi chú “đúng 10/chưa có key” bên dưới là lịch sử; trạng thái nghiệm thu mới nhất xem [GOONG_IMPLEMENTATION_REPORT.md](GOONG_IMPLEMENTATION_REPORT.md).

## Step 1 — Configuration and isolated HTTP client

Implemented:
- Optional GOONG_ENABLED, GOONG_REST_API_KEY and GOONG_MAP_TILES_KEY BuildConfig values.
- Defaults: disabled, blank REST key, blank tiles key. Existing local.properties entries do not need changing.
- GoongConfig reports REST and map availability independently.
- Named GoongClient and GoongRetrofit Hilt providers; no changes to the clients used by existing services.
- Request interceptor blocks disabled/unconfigured REST requests before network I/O, accepts only HTTPS rsapi.goong.io, and adds the REST key.
- No HTTP body/URL logging, automatic connection retry or redirect on this client.
- Explicit connect/read/call timeouts. Retry and usage limits at repository level are future work.

The paragraph above describes the foundation step. The continuation below now connects search and maps when keys are available. Missing keys still preserve the original search provider; no Goong requests are initiated just by constructing these classes.

### Local configuration

When ready, append these entries to the existing root local.properties. Preserve sdk.dir and all existing entries. Do not enclose values in quotes.

```properties
GOONG_ENABLED=false
GOONG_REST_API_KEY=
GOONG_MAP_TILES_KEY=
```

Later, enter real keys and set GOONG_ENABLED=true. Sync Gradle, rebuild and reinstall: BuildConfig is generated at build time, so editing local.properties alone does not update an installed APK. Keys are separate; REST operations and map loading will be gated independently. These configuration names are specific to TravelMate.

### Manual verification for step 1

1. Leave all three entries absent, or use the empty/false configuration above.
2. Sync Gradle and run the app from Android Studio.
3. Open Explore, search for a destination, open its details, and open Create Trip. Expected: existing provider behavior; no requirement to enter a Goong key.
4. Open an existing trip and Stays. Expected: existing Nuitee/Supabase flow. Any existing provider/deployment error is independent of this step.
5. In Android Studio App Inspection / Network Inspector, filter for rsapi.goong.io and tiles.goong.io. Expected: no Goong network activity. Check the inspector is actually attached by observing existing requests too; silence alone is insufficient evidence.
6. Set GOONG_ENABLED=true, leave both keys blank, rebuild and repeat. Expected: no Goong network activity or missing-key startup crash. Screens are not wired to Goong yet.
7. Optional developer check: in a temporary local debug caller, use the Hilt client named GoongClient to execute an HTTPS request to rsapi.goong.io. With disabled configuration it must fail with the disabled message; with enabled/blank REST key it must fail with the missing-key message before a network call. No screen currently exposes this check. Do not interpret step 5 as testing this interceptor branch.
8. Restore GOONG_ENABLED=false until the next integration steps.

Compile verification does not verify a real Goong response, runtime map rendering or R8 packaging. Live authentication and billing checks require actual keys later.

Verification performed on 2026-12-15: `:app:compileDebugKotlin` passed (including BuildConfig generation and KSP/Hilt). `git diff --check` passed; an existing ProGuard line-ending warning remains. Runtime/manual cases above have not been executed. The terminal needed the Android Studio bundled JDK for this build; no system Java settings were modified.

## Original roadmap (historical; see current progress below)

| Step | Deliverable | Manual acceptance check | Status |
| --- | --- | --- | --- |
| 2 | Confirm V2 contracts, DTOs/mappers, provider-aware place identity | Sample responses map correctly; old Geoapify/Nuitee IDs remain unchanged | Pending |
| 3 | Repository cache, duplicate-request suppression and request accounting | Identical queries share results; failures stop; no hidden fallback request chain | Pending |
| 4 | Autocomplete + Place Detail in Explore/Create Trip | Rapid typing waits; selection resolves one place; no bulk image/detail fetching | Pending |
| 5 | Forward + Reverse Geocode and confirmed map point selection | Geocode only on confirm; map dragging makes no reverse-geocode call | Pending |
| 6 | MapLibre/Goong tiles and Android location permissions | Open/back/rotate; deny/grant permission; camera moves without REST calls | Pending |
| 7 | Static Map previews and hotel markers using Nuitee coordinates | List/map toggle reuses hotel results; previews load only when needed | Pending |
| 8 | Direction + Distance Matrix | Explicit route action; changed vehicle recalculates; ordinary marker selection does not | Pending |
| 9 | Trip optimization preview and confirmed save | Fixed-time activities checked; dismissing preview preserves itinerary | Pending |
| 10 | Geo location v2 | Confirm Goong's exact contract first; validate accuracy and failure UI | Pending: provider documentation required |
| 11 | End-to-end, offline, quotas, R8 and cost review | Real keys, device build, request counts compared with Goong dashboard | Pending |

All nine REST products remain in scope. Map loads are a separate usage category. Do not infer Matrix billable units, trial expiration, Geolocation request format or cache rights from the price screenshot. Confirm them in the account/provider documentation before enabling the corresponding behavior. Offline caching of provider content follows provider terms.

Current work does not deploy a backend or call Goong to verify trial credits. A device-local request counter cannot enforce an account-wide spending cap.

## Báo cáo triển khai tiếp theo — 2026-12-15

### Trạng thái thực tế

| Hạng mục | Đã triển khai | Giới hạn cần biết |
| --- | --- | --- |
| Nhận diện nhà cung cấp | Prefix goong_ và geoapify_ độc lập, không đổi ID cũ | Không gộp địa điểm theo tên |
| Autocomplete V2 | Explore và tạo chuyến đi; chờ 500 ms, tối thiểu 3 ký tự | Chưa kiểm chứng phản hồi bằng key thật |
| Place Detail V2 | Chỉ tải địa điểm được chọn; tạo chuyến đi đợi resolve xong | Snapshot địa điểm được chọn ghi vào bảng destinations hiện có; cache request chỉ ở RAM |
| Forward Geocode V2 | Nhập địa chỉ xuất phát rồi bấm tìm trong hộp bản đồ | Không gọi khi đang gõ |
| Reverse Geocode V2 | Nhấn giữ bản đồ rồi xác nhận dùng điểm xuất phát | Không gọi khi kéo hoặc zoom |
| Direction V2 | Nút xem đường đi; vẽ polyline và hiện km/phút | Hiện chỉ ô tô, chưa phải dẫn đường theo từng chặng trực tiếp |
| Distance Matrix V2 | Stays → Bản đồ → So sánh; một điểm gốc và tối đa 10 chỗ ở | Sắp xếp kết quả so sánh riêng; không tự gọi matrix cho toàn bộ danh sách |
| Trip V2 | Tab Lịch trình → tối ưu ngày đang chọn → xác định vị trí → xác nhận tọa độ → tính → xem trước → áp dụng | Chỉ đúng 10 điểm trong tích hợp này; chặn phương án làm di chuyển hoạt động có giờ cố định; chưa kiểm chứng API thật |
| Bản đồ tương tác | MapLibre Android 11.8.0, nền Goong, marker Nuitee, map chi tiết địa điểm và khách sạn | Cần tiles key; có fallback khi chưa cấu hình. Chưa xác minh hiển thị trên thiết bị với key thật |
| Vị trí Android | Xin quyền khi bấm, lấy một vị trí, timeout 20 giây và hủy listener khi đóng | Đây không phải Goong Geo location V2; chưa hiển thị vòng tròn độ chính xác |
| Static Map | Sau Direction, nút Xem ảnh tuyến đường gọi /staticmap/route theo tài liệu công khai | Endpoint không có /v2; cần xác nhận tương ứng sản phẩm/quota V2 trên tài khoản. Ảnh mini map cũ vẫn dùng Geoapify |
| Geo location V2 | Chưa nối | Chờ hợp đồng endpoint/input/output từ Goong; không thay bằng GPS rồi báo hoàn thành API này |
| Bộ đếm | Đếm REST request theo endpoint và cache hit trong phiên | Chưa có dashboard trong app, chi phí ước tính, quota tập trung hay số Map Loads thực tế |
| Offline | Dùng snapshot địa điểm cũ khi Goong không đọc được; cache request tối đa 128 mục trong RAM | Chưa có gói bản đồ offline; không đảm bảo tìm kiếm/tuyến mới khi mất mạng |

### Kiểm soát request

- Chưa có REST key: chọn Geoapify trước khi tìm, không gửi request Goong lỗi rồi mới fallback.
- Có REST key và bật Goong: chỉ dùng Goong cho truy vấn đó; lỗi không tự gọi thêm Geoapify.
- Cache request: 10 phút cho autocomplete/geocode, 30 phút cho chi tiết, 15 phút cho route/matrix/trip; tối đa 128 mục trong phiên, lỗi không cache.
- Mutex hiện tuần tự hóa các request cache của Goong để gộp yêu cầu trùng; đây là lựa chọn đơn giản, có thể tăng thời gian đợi khi nhiều request khác nhau cùng chạy.
- Các gợi ý Geoapify không tìm ảnh từng dòng nữa. Ảnh được tìm khi mở chi tiết địa điểm thiếu ảnh.
- Chuyển List/Map không gọi lại Nuitee. MapView chỉ tạo sau khi bật Goong và có tiles key.
- Hủy coroutine cũ không bảo đảm Goong không tính phí request đã tới server.

### Kiểm tra thủ công khi CHƯA có key

1. Giữ GOONG_ENABLED=false, để trống hai key; Sync và Run app.
2. Explore: gõ nhanh một tên, dừng khoảng nửa giây. Kiểm tra chỉ tìm sau khi dừng; dưới 3 ký tự không có request tìm trực tuyến mới. Không có request Unsplash/Pixabay cho từng gợi ý. Yêu cầu đã gửi trước khi đổi từ khóa vẫn có thể xuất hiện trong Inspector.
3. Tạo chuyến đi: nhập và chọn địa điểm cũ; sửa từ khóa sau khi chọn. Không được giữ destinationId/ảnh bìa của lựa chọn cũ cho tên mới.
4. Stays: tìm khách sạn, bật Bản đồ rồi về Danh sách. Khi thiếu key phải có thông báo cấu hình, danh sách vẫn xem được, thao tác chuyển tab không gửi thêm request Nuitee.
5. Chi tiết khách sạn có tọa độ: mở Bản đồ và đường đi rồi đóng. Không được crash khi thiếu key. Quay lại chi tiết địa điểm: nút chỉ đường cũ vẫn là fallback khi chưa bật bản đồ Goong.
6. Trong hộp bản đồ khách sạn, bấm dùng vị trí hiện tại. Lần đầu mới hỏi quyền. Từ chối: hiện hướng dẫn nhập địa chỉ/chọn điểm. Cho phép: lấy vị trí một lần. Tắt dịch vụ vị trí hoặc không nhận được fix: có thông báo lỗi/timeout. Đóng hộp thoại phải dừng nhận vị trí.
7. Network Inspector: không có rsapi.goong.io hoặc tiles.goong.io khi chưa bật/cấp key. Vị trí từ Android không phải một truy vấn Goong.

### Kiểm tra thủ công sau khi THÊM key

Thêm vào local.properties, giữ nguyên các cấu hình hiện có:

```properties
GOONG_ENABLED=true
GOONG_REST_API_KEY=YOUR_REAL_REST_KEY
GOONG_MAP_TILES_KEY=YOUR_REAL_MAP_TILES_KEY
```

Sync, rebuild và cài lại app. Không dán giá trị ví dụ làm key thật.

1. Explore: nhập tên địa điểm, đợi gợi ý. Một truy vấn mới cần một autocomplete; bấm kết quả mới lấy detail. Kiểm tra ID goong_, địa chỉ và thứ tự latitude/longitude. Lặp truy vấn trong cùng phiên còn TTL: không gọi lại Goong.
2. Tạo chuyến đi: chọn gợi ý Goong. Trong lúc lấy detail, nút tiếp tục hiển thị loading; khi hoàn tất mới dùng destinationId đã resolve. Đổi lựa chọn liên tục: kết quả cũ không được ghi đè lựa chọn mới.
3. REST key sai nhưng có giá trị: báo lỗi provider; không được thấy request Geoapify thứ hai chạy tự động cho cùng truy vấn.
4. Stays → Bản đồ: khách sạn có tọa độ hợp lệ được vẽ marker. Bấm marker mở đúng khách sạn. Khách sạn thiếu tọa độ vẫn có trong danh sách, không tự đưa về (0,0).
5. Chi tiết địa điểm hoặc khách sạn → bản đồ: nhập địa chỉ xuất phát, bấm tìm. Xác minh một forward geocode. Nhấn giữ bản đồ chỉ chọn nháp; bấm dùng điểm mới phát sinh reverse geocode.
6. Bấm xem đường đi: một Direction, tuyến vẽ đúng, có khoảng cách và thời gian. Kéo/zoom hoặc bấm marker không phát sinh Direction mới. Bấm lại cùng tham số trong TTL dùng cache.
7. Stays → Bản đồ → So sánh: chọn xuất phát, bấm so sánh. Matrix chỉ có 1 origin và tối đa 10 destinations; có thời gian từng chỗ ở, sắp xếp tăng dần. Đổi xuất phát rồi so sánh cần request mới.
8. Bật/tắt màn hình, Home/quay lại, đóng/mở hộp bản đồ và xoay máy. Kiểm tra MapView không crash/leak hoặc gửi request REST do lifecycle. Một lần mở lại bản đồ có thể tạo Map Load mới.
9. Ngắt mạng sau khi đã tải: cache RAM còn TTL có thể dùng lại; địa điểm đã lưu có snapshot. Không coi nền bản đồ chưa tải/tuyến chưa tải là hoạt động offline.
10. Sau Direction, bấm Xem ảnh tuyến đường: phát sinh một request /staticmap/route; bấm lại dùng ảnh RAM. Đổi xuất phát phải bỏ ảnh cũ. Ảnh không ghi vào disk cache. Xác nhận cách tính phí/phiên bản endpoint này trước nghiệm thu Static Map V2.
11. Tab Lịch trình → tối ưu ngày đang chọn. Dưới/khác 10 hoạt động: thông báo giới hạn và không gọi API. Đủ 10: nút xác định vị trí chỉ gọi geocode cho mục thiếu tọa độ, hiện bản đồ để kiểm tra; xác nhận mới gọi Trip. Phương án thiếu/trùng waypoint_index phải báo lỗi. Phương án di chuyển hoạt động có giờ cố định phải bị chặn.
12. Xem trước rồi Đóng: lịch trình gốc giữ nguyên. Bấm Áp dụng mới lưu bằng Firestore transaction: kiểm tra thành viên/quyền, so sánh nguyên ngày với snapshot gốc, chỉ cập nhật itinerary. Thử sửa ngày đó bằng thiết bị khác trước khi áp dụng: phải báo xung đột. Transaction cần mạng, chưa có hàng đợi tối ưu offline. Trường latitude/longitude mới của TripActivity là optional, dữ liệu cũ không có vẫn đọc được; Room dùng JSON converter nên không thêm cột database.
13. Đối chiếu số request và Map Loads với Dashboard Goong; các bộ đếm trong app không phải hóa đơn.

### Các việc chưa thể báo hoàn thành

Chưa nghiệm thu 9/9 API: Geo location V2 cần tài liệu endpoint/input/output; Static Map có triển khai endpoint công khai nhưng cần xác nhận sản phẩm/quota V2. Không tự gọi Trip hoặc thay đổi lịch trình khi mở chuyến đi. Các trường hợp key sai/quota hết/lỗi mạng, bản đồ thực tế, transaction và quyền Firestore vẫn cần chạy bằng tài khoản/thiết bị thật. Chưa triển khai cảnh báo ngân sách theo USD hay hard cap toàn tài khoản; không coi bộ đếm trong phiên là hệ thống billing.

Tài liệu đã đối chiếu:
- https://help.goong.io/kb/rest-api-v2/
- https://help.goong.io/kb/rest-api-v2/trip-rest-api-v2/trip-v2/
- https://help.goong.io/kb/rest-api/static-map-static-map/staticmap-ban-do-tinh/
- https://maplibre.org/maplibre-native/android/examples/getting-started/

### Kiểm tra đã thực hiện cho đợt triển khai này

- Đã chạy Kotlin compile, Hilt/KSP, unit tests và assembleDebug có R8.
- 14 test mới: 9 mapper/status/route/trip, 3 cache (gộp request đồng thời, hết TTL, không cache lỗi), 2 giải mã polyline. Tổng suite hiện có 17 test. Đây không phải test live API, render bản đồ, GPS hay Firestore transaction.
- ADB không có thiết bị/emulator kết nối nên chưa kiểm tra thao tác giao diện, cấp quyền hoặc render native trên máy thật.
- Terminal gặp lỗi PKIX khi tải thư viện mới bằng JDK hiện tại. Lần build kiểm tra dùng JDK của Android Studio cùng Windows certificate store; không tắt xác thực TLS hoặc sửa trust store hệ thống.
- Còn cảnh báo API annotation MapLibre deprecated, debug minify và annotation Kotlin; build thành công không đồng nghĩa đã nghiệm thu runtime.

## Rà soát UI và trạng thái chờ API

Đã bổ sung các trạng thái chung: dịch vụ chưa bật, thiếu dịch vụ bản đồ, chỉ xem bản đồ, chỉ dùng công cụ đường đi, đang tải, lỗi kết nối/quyền/quota, thiếu tọa độ và lưu thành công. Thông báo trong màn hình và toast giúp người dùng hiểu thao tác; không tạo push notification hoặc yêu cầu quyền thông báo hệ thống.

### Thay đổi sau rà soát

- Nút tìm địa chỉ, xác nhận điểm xuất phát, Direction, Matrix, Static Map bị khóa khi REST chưa sẵn sàng; nút lấy vị trí Android vẫn dùng độc lập.
- Tối ưu yêu cầu cả bản đồ và REST để người dùng kiểm tra vị trí; ngày khác 10 hoạt động có thông báo giới hạn rõ ràng.
- Có spinner tải nền bản đồ, timeout 20 giây và nút thử tải lại theo thao tác người dùng. Retry tạo lại MapView, có thể tính Map Load mới; không tự retry liên tục.
- Mỗi tác vụ hiển thị tên đang xử lý. Lỗi mạng không in URL hoặc key ra UI; lỗi quyền và quota có thông báo riêng.
- Có nút mở cài đặt quyền vị trí sau khi từ chối, điểm nháp được vẽ marker, và hộp bản đồ tránh bàn phím che phần nhập.
- Stays phân biệt không có khách sạn với khách sạn thiếu tọa độ; kết quả thiếu tọa độ vẫn xem được trong danh sách.
- Chi tiết địa điểm có thêm lối mở bản đồ trong ứng dụng ngay khi chưa có key để kiểm tra thông báo chờ. Nút chỉ đường đổi nhãn đúng theo luồng đang dùng; không mở tọa độ thiếu/không hợp lệ.
- Tối ưu xóa preview cũ trước lần resolve/tính mới, xóa trạng thái saved khi đóng và chặn callback cũ ghi lại loading/error. Có thể dừng/đóng khi đang tính; khi đang lưu thì chờ kết quả để tránh hiểu nhầm đã hủy ghi dữ liệu.
- Lưu tối ưu thành công hiện toast. Đóng preview không lưu.
- Kiểm tra cấu trúc response trước khi cache, tránh lưu response HTTP thành công nhưng thiếu trường bắt buộc rồi trả lại lỗi cũ khi người dùng thử lại.

### Checklist thủ công cho đợt rà soát

| Trường hợp | Thao tác | Kỳ vọng |
| --- | --- | --- |
| Chưa có key | Giữ GOONG_ENABLED=false, Sync/Run; mở bản đồ Stays/chi tiết và tối ưu lịch trình | Thông báo chờ rõ ràng, nút cần dịch vụ bị khóa, vẫn đóng/quay về danh sách được; không request Goong |
| Chỉ có Map Tiles | Sau khi có key thật: bật dịch vụ, chỉ thêm tiles key | Xem bản đồ được, geocode/định tuyến bị khóa và có giải thích |
| Chỉ có REST | Chỉ thêm REST key thật | Công cụ nhập địa chỉ/GPS và tính đường đi dùng được, map hiển thị thông báo; tối ưu bị khóa vì chưa kiểm tra được vị trí trên bản đồ |
| Đủ hai key | Sync/rebuild và Run | Nút khả dụng sau khi có đủ đầu vào; không gọi API chỉ vì mở thông báo |
| Lỗi tải nền | Mở map khi không có mạng | Có loading rồi thông báo lỗi; chỉ bấm thử lại mới khởi tạo lại map |
| Thiếu tọa độ | Dùng dữ liệu khách sạn không có lat/lng | Có thông báo số chỗ ở chưa vẽ được; vẫn có thẻ trong danh sách |
| Quyền bị từ chối | Bấm lấy vị trí rồi từ chối | Có hướng dẫn và nút mở cài đặt; nhập địa chỉ vẫn là lựa chọn khi REST sẵn sàng |
| Bàn phím | Mở hộp bản đồ, nhập địa chỉ, xoay máy/đóng | Các trường và nút cuộn được; không crash; tác vụ bị hủy khi đóng, chưa cam kết giữ form qua xoay máy |
| Tính lại bị lỗi | Có preview tối ưu, bấm xác định vị trí/tính lại rồi gây lỗi mạng | Preview cũ bị xóa; không áp dụng được phương án cũ bằng nhầm |
| Lưu/mở lại | Lưu tối ưu thành công rồi mở hộp tối ưu lần nữa | Toast một lần, hộp không tự đóng do trạng thái saved lần trước |
| Ngày chưa đủ điều kiện | Mở tối ưu ngày có dưới/khác 10 hoạt động | Hiện lý do, nút tính bị khóa, không gọi geocode/Trip |

Các ma trận bật/tắt key còn được kiểm tra bằng unit test không dùng key thật; không nhập key giả chỉ để thử các nhánh này trên mạng. Runtime/render và phản hồi API thật cần thiết bị và key ở bước nghiệm thu tiếp theo.

Kiểm tra tự động đợt rà soát: bổ sung 9 test (5 tổ hợp kích hoạt dịch vụ, 3 thông báo lỗi và 1 response sai cấu trúc không bị cache), tổng 26 test. Không thay thế checklist runtime: chưa có thiết bị ADB và chưa dùng key thật để xác minh bản đồ, quota hoặc khả năng định tuyến.

Kết quả lần build cuối sau các thay đổi UI: `:app:testDebugUnitTest :app:assembleDebug` thành công, có bước R8; 26 test không lỗi. APK ở `app/build/outputs/apk/debug/app-debug.apk`. Các cảnh báo deprecated và cấu hình debug hiện có vẫn còn; chưa kiểm tra render native hay toàn bộ checklist trên thiết bị.
