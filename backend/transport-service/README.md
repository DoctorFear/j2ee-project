# Transport Service

Service vận tải quản lý 10 bảng theo mô hình FUTA MVP trên MySQL. Flyway áp dụng migration và Hibernate kiểm tra schema khi khởi động.

## Chạy local

Tạo database `futabus_transport_service` trên MySQL và cấp quyền cho tài khoản kết nối. Có thể khai báo các thông số kết nối trong `application-local.yml` theo mẫu `application.example.yaml`. Khi chỉ chạy MySQL bằng Docker Compose, đổi cổng trong `DB_URL` thành `3307`.

| Biến môi trường     | Giá trị mặc định                                             |
| ------------------- | ------------------------------------------------------------ |
| `DB_URL`            | `jdbc:mysql://localhost:3306/futabus_transport_service` kèm tham số trong cấu hình mẫu |
| `DB_USERNAME`       | `root`                                                       |
| `DB_PASSWORD`       | Chuỗi rỗng                                                   |
| `AUTH_JWT_SECRET`   | Bắt buộc và phải khớp Auth                                   |
| `BOOKING_SERVICE_URL` | `http://localhost:8082`                                     |
| `BOOKING_INTERNAL_KEY` | Khớp khóa nội bộ của Booking để lấy số vé và doanh thu    |
| `BOOKING_STATISTICS_SYNC_ENABLED` | `true`                                               |
| `BOOKING_STATISTICS_SYNC_DELAY`   | `PT1M`                                                |
| `FUTA_SEED_ENABLED` | `true` trong profile `local`                                 |

Cài thư viện JWT theo [hướng dẫn chạy local của backend](../README.md#build-backend-với-maven), sau đó chạy `./mvnw spring-boot:run` từ thư mục `transport-service`. URL gốc khi gọi trực tiếp là `http://localhost:8081/api/transport-service`. Qua Gateway, gọi `http://localhost:8080` với đường dẫn tài nguyên tương ứng (ví dụ `/trips`, `/routes`). Seed local tạo các chuyến mẫu còn thiếu theo lịch tại lần tạo đầu tiên.

### Schema MySQL và dữ liệu cũ

[Migration V1](src/main/resources/db/migration/V1__create_transport_schema.sql) tạo schema MySQL và lưu ngày giờ chuyến theo giờ Việt Nam. V2 và V3 giữ số phiên bản Flyway cho schema hiện tại. V4 thêm thời điểm đối soát gần nhất với Booking cho từng bản ghi thống kê. Nếu cần dữ liệu từ PostgreSQL cũ, sao lưu và chuyển dữ liệu vào schema MySQL riêng để kiểm tra trước khi sử dụng.

## API

Phản hồi thành công dùng `ApiResponse` với `success`, `data` và `timestamp`. Lỗi dùng `application/problem+json` với `status`, `detail`, `errorCode` và `errors` khi có lỗi trường. Tạo mới thường trả `201` và `Location`, đọc và cập nhật trả `200`, xóa trả `204`.

Schema và API dùng giờ Việt Nam (`Asia/Ho_Chi_Minh`). Ngày giờ có định dạng ISO local datetime, ví dụ `2026-11-23T08:00:00` là 8 giờ sáng tại Việt Nam. API lọc ca trực theo ngày Việt Nam. `licenseExpiryOn` là ngày lịch, định dạng `YYYY-MM-DD`. Giá vé và các khoản tiền tính bằng VND nguyên.

### Cách gọi API

- **Qua API Gateway (cổng 8080):** Gateway tự động áp dụng filter `PrefixPath=/api/transport-service`, client gọi theo đường dẫn tài nguyên không có tiền tố `/api`. Ví dụ: `http://localhost:8080/trips`, `http://localhost:8080/routes`, `http://localhost:8080/driver/trips`.
- **Gọi trực tiếp Transport Service (cổng 8081):** Servlet context-path là `/api/transport-service`. Ví dụ: `http://localhost:8081/api/transport-service/trips`.
- Các thao tác ghi tài nguyên vận tải yêu cầu Bearer token Admin qua cả hai địa chỉ. API lịch và trạng thái chuyến dùng token Driver hoặc Admin.

| Tài nguyên     | Endpoint qua Gateway (:8080)   | Endpoint trực tiếp (:8081)                         | Thao tác                                                                                                                    |
| -------------- | ------------------------------ | -------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- |
| Trạm           | `/stations`                    | `/api/transport-service/stations`                  | CRUD trạm. `GET /stations/{id}?at=...` lấy địa chỉ hiệu lực tại thời điểm theo giờ Việt Nam.                                |
| Địa chỉ trạm   | `/stations/{id}/addresses`     | `/api/transport-service/stations/{id}/addresses`   | GET và POST danh sách địa chỉ. POST nhận `address` và `effectiveFromAt`. PUT trạm thêm bản ghi khi địa chỉ đổi.             |
| Đoạn đường mẫu | `/stations/segments`           | `/api/transport-service/stations/segments`         | CRUD đoạn đường mẫu, nhận `fromStationId`, `toStationId`, `distanceKm` và `durationMinutes`.                               |
| Tuyến          | `/routes`                      | `/api/transport-service/routes`                    | CRUD tuyến. GET hỗ trợ lọc `?status=...`. PUT nhận các trường lúc tạo và `status` (ACTIVE, INACTIVE). Kiểm tra an toàn khi xóa (`TRANSPORT_ROUTE_PINNED`, `TRANSPORT_ROUTE_HAS_STOPS`). |
| Điểm dừng      | `/route-stops`                 | `/api/transport-service/route-stops`               | CRUD điểm dừng trên tuyến. GET danh sách hỗ trợ lọc theo tuyến `?routeId=...`. Ràng buộc: thứ tự từ 1, điểm 1 có khoảng cách và offset = 0.                                              |
| Xe             | `/vehicles`                    | `/api/transport-service/vehicles`                  | CRUD xe. GET hỗ trợ lọc `?status=...&type=...`. PUT `/vehicles/{id}` cập nhật thông tin và trạng thái. `PUT /vehicles/{id}/status` đổi nhanh trạng thái (ACTIVE, MAINTENANCE, INACTIVE). Kiểm tra an toàn khi xóa (`TRANSPORT_VEHICLE_IN_USE`). |
| Tài xế         | `/drivers`                     | `/api/transport-service/drivers`                   | CRUD tài xế. GET hỗ trợ lọc `?status=...`. PUT nhận các trường lúc tạo và `status` (ACTIVE, INACTIVE). Kiểm tra an toàn khi xóa (`TRANSPORT_DRIVER_IN_USE`). |
| Chuyến         | `/trips`                       | `/api/transport-service/trips`                     | POST và GET chuyến. GET hỗ trợ phân trang (`page`, `size`) kèm headers (`X-Total-Count`, `X-Total-Pages`, `X-Page-Number`, `X-Page-Size`) và bộ lọc động (`routeId`, `status`, `saleStatus`, `departureDate`, `fromDepartureAt`, `toDepartureAt`). GET, PUT và DELETE `/trips/{id}`. PUT và DELETE áp dụng cho bản nháp (DRAFT). |
| Phân công      | `/trip-drivers`                | `/api/transport-service/trip-drivers`              | POST, GET, DELETE phân công tài xế. POST nhận `tripId`, `driverId` và `role` (PRIMARY, RELIEF).                             |
| Thống kê vé    | `/trip-statistics`             | `/api/transport-service/trip-statistics`           | POST nhận ingest thống kê vé. GET danh sách hoặc GET theo chuyến tại `/trip-statistics/{tripId}`.                           |
| Hồ sơ tài xế   | `/driver/trips/profile`        | `/api/transport-service/driver/trips/profile`      | GET lấy hồ sơ dựa trên JWT. Admin có thể tra hộ theo `driverId` hoặc `phone`. |
| Lịch ca trực   | `/driver/trips`                | `/api/transport-service/driver/trips`              | GET lấy lịch theo JWT, hỗ trợ lọc `date`. Admin có thể tra hộ theo `driverId` hoặc `phone`. |
| Trạng thái xe  | `/driver/trips/{code}/status`  | `/api/transport-service/driver/trips/{code}/status`| PUT: Tài xế cập nhật trạng thái chuyến (`?status=RUNNING` hoặc `COMPLETED`).                                                |

### Lập tuyến và công bố chuyến

1. Tạo các trạm. Tạo tuyến với `code`, `versionNo` (mặc định 1), `name`, `basePrice`, `effectiveFromAt` và `effectiveToAt` tùy chọn. Các phiên bản cùng mã dùng khoảng hiệu lực `[effectiveFromAt, effectiveToAt)` riêng.
2. Tạo điểm dừng với `routeId`, `stationId`, `stopOrder`, `distanceKm`, `offsetMinutes`, `allowPickup` và `allowDropOff`. Một tuyến dùng được cần ít nhất hai điểm, thứ tự liên tục từ 1 và cự ly, phút lũy kế tăng dần từ 0. Điểm đầu đón khách và điểm cuối trả khách. Khi đã có chuyến tham chiếu, lộ trình được ghim vào phiên bản đó.
3. Tạo chuyến `DRAFT` với `code`, `routeId`, `departureAt`, `arrivalAt` và `ticketPrice`. `vehicleId` có thể trống. Giờ đến theo lịch bằng giờ đi cộng `offsetMinutes` của điểm cuối.
4. Phân xe và tài xế, sau đó gọi `POST /trips/{id}/publish`. Service kiểm tra tuyến hiệu lực, xe hoạt động, đúng một tài xế chính, tài xế hoạt động và lịch điều phối của xe, tài xế.

| Thao tác                   | Endpoint qua Gateway                                              | Dữ liệu                                      |
| -------------------------- | ----------------------------------------------------------------- | -------------------------------------------- |
| Phân hoặc đổi xe           | `PUT /trips/{id}/vehicle`                                         | `vehicleId`                                  |
| Thay tài xế chính          | `PUT /trips/{id}/primary-driver`                                  | `driverId`                                   |
| Mở, tạm dừng hoặc đóng bán | `PUT /trips/{id}/sale-status`                                     | `saleStatus` (OPEN, PAUSED, CLOSED)          |
| Cập nhật ước tính          | `PUT /trips/{id}/estimate`                                        | `estimatedDepartureAt`, `estimatedArrivalAt` |
| Xuất bến hoặc hoàn thành   | `PUT /driver/trips/{code}/status?status=RUNNING` hoặc `COMPLETED` | Tham số `status`                             |
| Hủy trước khi xuất bến     | `POST /trips/{id}/cancel`                                         | `reason`                                     |

Sau khi công bố, các mốc theo lịch được giữ cố định. Hệ thống ghi riêng giờ ước tính, giờ thực tế và thông tin hủy. Đổi xe được hỗ trợ ở bản nháp và chuyến đã công bố còn `NOT_OPEN`. Transport từ chối đổi loại hoặc sức chứa nếu xe đang gắn với chuyến `SCHEDULED` hoặc `RUNNING`. Mở bán yêu cầu còn ít nhất một chặng từ điểm đón chưa tới giờ đến điểm trả hợp lệ.

Trước khi hủy chuyến đang `OPEN`, chuyển trạng thái bán sang `PAUSED` hoặc `CLOSED`. Transport gọi `POST /internal/bookings/has-reservations?tripCode=…` kèm `X-Internal-Key` để kiểm tra ghế giữ còn hạn và vé còn hiệu lực. Chuyến vẫn giữ nguyên trạng thái nếu còn ghế, còn vé hoặc chưa đọc được Booking. Khách có thể hoàn tất đơn đang giữ khi tạm dừng bán. Nếu PayOS xác nhận tiền cho chuyến đã hủy, Booking ghi nhận giao dịch chờ đối soát và không phát vé.

### Đồng bộ thống kê vé

Transport định kỳ gọi `GET /internal/reports/trip-sales` của Booking cho các chuyến đã công bố, kể cả chuyến đã hoàn thành hoặc đã hủy sau khi công bố. Mặc định, lần đồng bộ đầu tiên bắt đầu sau một phút và các lần tiếp theo cách nhau một phút kể từ khi lần trước kết thúc. Số vé còn hiệu lực, tiền đã thu và tiền đã hoàn lần lượt lấy từ `bookedCount`, `grossRevenue` và `refundedAmount` của Booking. Khi Booking không phản hồi hoặc dữ liệu thiếu, Transport giữ số liệu đã lưu và thử lại ở lần sau. Phiên bản và `updatedAt` chỉ đổi khi số liệu thay đổi hoặc khi Booking tiếp quản bản ghi nhập tay.

POST `/trip-statistics` vẫn nhận `tripId`, `validTicketCount`, `collectedAmount`, `refundedAmount`, `sourceRevision` và `sourceAsOfAt` cho chuyến đã công bố chưa được Booking đồng bộ. Lần đầu trả `201`. Các lần sau trả `200` và chỉ thay số liệu khi phiên bản nhập tay mới hơn. Lần đồng bộ hợp lệ đầu tiên từ Booking bắt đầu một chuỗi phiên bản riêng từ `1`. Các yêu cầu nhập tay sau đó trả `409`. Số vé hợp lệ tối đa bằng sức chứa đã lưu và tiền hoàn tối đa bằng tiền đã thu. Báo cáo bỏ qua các bản ghi cũ vi phạm các điều kiện này hoặc thuộc chuyến chưa công bố.

Chạy `./mvnw test` để kiểm thử API với H2.
