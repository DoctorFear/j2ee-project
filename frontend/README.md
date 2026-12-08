# Frontend FUTA

Ứng dụng React và TypeScript cho khách hàng, quản trị vận tải và tài xế. Frontend dùng Vite để phát triển và tạo bản build tĩnh. Xem [README toàn hệ thống](../README.md) để chạy backend.

## Chức năng chính

- **Admin:** dashboard tổng quan vận hành và 8 nhóm dữ liệu Transport; quản lý CRUD toàn diện (Trạm, Tuyến, Điểm dừng, Phương tiện, Tài xế, Chuyến xe, Phân công tài xế, Thống kê chuyến). Hỗ trợ form cập nhật, hành động vòng đời chuyến (phát hành, đổi trạng thái bán, chỉnh giờ ước tính, hủy chuyến), đổi nhanh trạng thái xe, kiểm tra ràng buộc an toàn và phân quyền chỉnh sửa theo trạng thái bản nháp (DRAFT). Có giao diện sáng/tối và menu responsive.
- **Tài khoản Admin:** xem họ tên, tên đăng nhập, email, số điện thoại và vai trò tại `/admin/account`; mở từ avatar hoặc menu “Thông tin tài khoản”.
- **Tài khoản:** đăng nhập, Google Sign-In, phân quyền tuyến đường, quản lý hồ sơ và phiên đăng nhập dùng chung.
- **Khách hàng:** tìm chuyến, chọn ghế, giữ chỗ và thanh toán qua Booking Service (tích hợp PayOS VietQR), xem danh sách vé điện tử tại `/my-tickets`.
- **Tài xế:** xem lịch ca trực chuyến đi, quản lý danh sách hành khách theo trạm đón/trả, quét mã QR soát vé tự động hoặc nhập 4 số cuối SĐT, cập nhật trạng thái chuyến xe (`RUNNING`, `COMPLETED`).

## Cài đặt

Cần Node.js 22.12+, 24 hoặc 26+ và npm. Có thể dùng Node.js 24 để chạy local.

Trong thư mục `frontend/`:

```bash
npm ci
cp .env.example .env.development
npm run dev
```

Với PowerShell, dùng `Copy-Item .env.example .env.development` thay cho `cp`. Chỉ sao chép khi chưa có cấu hình riêng. Mở http://127.0.0.1:5173.

## Sử dụng

Chạy Auth, Transport, Booking và Gateway theo [README backend](../backend/README.md). Đăng nhập bằng tài khoản có vai trò phù hợp do Auth cấp.

| URL                                                      | Chức năng                                    |
| -------------------------------------------------------- | -------------------------------------------- |
| `/`                                                      | Tìm chuyến từ catalog Booking                |
| `/trips/:code/book`                                      | Chọn ghế, giữ chỗ và thanh toán              |
| `/trips/payment/book?bookingId=…`                        | Theo dõi kết quả thanh toán                  |
| `/my-tickets`, `/profile`                                | Vé của tài khoản và hồ sơ Member             |
| `/login`, `/register`                                    | Đăng nhập, đăng ký                           |
| `/forgot-password`, `/reset-password`                    | Khôi phục mật khẩu                           |
| `/admin`                                                 | Tổng quan vận hành                           |
| `/admin/account`                                         | Xem thông tin tài khoản Admin đang đăng nhập |
| `/admin/stations`, `/admin/routes`, `/admin/route-stops` | Trạm, tuyến và lộ trình                      |
| `/admin/vehicles`, `/admin/drivers`, `/admin/trips`      | Phương tiện, tài xế và chuyến                |
| `/admin/trip-drivers`, `/admin/trip-statistics`          | Phân công và thống kê                        |
| `/driver/trips`                                          | Lịch ca trực của tài xế                      |
| `/driver/trips/:code/passengers`                         | Danh sách hành khách đón/trả theo chuyến     |
| `/driver/trips/:code/scan`                               | Quét mã QR và soát vé trực tiếp              |

## Cấu hình

| Biến                    | Ý nghĩa                                                                                |
| ----------------------- | -------------------------------------------------------------------------------------- |
| `VITE_API_BASE_URL`     | URL Gateway chạy local, ví dụ `http://localhost:8080`.                                 |
| `VITE_GOOGLE_CLIENT_ID` | Client ID Google OAuth dùng khi chạy local. Bỏ trống để không khởi tạo Google Sign-In. |

Khởi động lại Vite khi sửa `.env.development`. Biến `VITE_*` được đưa vào trình duyệt, chỉ chứa cấu hình công khai.

## Cấu trúc mã nguồn

```text
src/
  app/
    routes.tsx         # Nơi duy nhất khai báo toàn bộ route
    guards/            # Kiểm tra đăng nhập và role trước khi mở màn hình
    layouts/           # Layout Admin, header Customer
    providers/         # Context và vòng đời ứng dụng
    pages/             # Các trang lỗi hệ thống
    stores/            # Trạng thái giao diện của layout
  api/                 # HTTP client, token storage và chuẩn hóa lỗi
  components/
    ui/                # Button, input, dialog, table và UI cơ bản
    shared/            # Bảng dữ liệu, thông báo và trạng thái hiển thị
  features/
    auth/              # Phiên, API và các trang xác thực
    admin/             # Nghiệp vụ tài khoản Admin, dashboard và Transport
    account/           # Hồ sơ và đổi mật khẩu
    customer/          # Search, booking, tickets, model và demo
    driver/            # Trang Driver
  lib/                 # Cấu hình, định dạng và hook tiện ích
  styles/              # CSS nền
  test/                # Thiết lập kiểm thử
```

Toàn bộ route, kể cả các trang Admin, được khai báo tại `src/app/routes.tsx`. Layout/provider thuộc `app/`; UI chung thuộc `components/`; feature giữ màn hình, dữ liệu và nghiệp vụ. ESLint kiểm tra ranh giới này.

Phần quản trị Transport được chia theo nghiệp vụ trong `src/features/admin/transport/`:

```text
transport/
  stations/            # Trạm và bến xe
    api.ts             # Gọi API trạm, bao gồm cập nhật
    module.ts          # Cột bảng, trường nhập và giá trị mặc định
    schema.ts          # Kiểm tra dữ liệu tạo và sửa trạm
    types.ts           # Kiểu dữ liệu trạm
    pages/             # Trang danh sách và chi tiết
  routes/              # Tuyến vận tải
  route-stops/         # Điểm dừng, kèm hook và bộ lọc theo tuyến
  vehicles/            # Phương tiện
  drivers/             # Tài xế
  trips/               # Chuyến xe và thông tin liên quan
  trip-drivers/        # Phân công tài xế
  trip-statistics/     # Thống kê chuyến
  shared/
    api/               # Cách gọi các endpoint CRUD có cùng cấu trúc
    hooks/             # Mỗi hook phụ trách một việc: tải, lưu, xóa, form hoặc danh sách
    queries/           # Khóa cache và cấu hình truy vấn
    components/        # Bảng, bộ lọc, trường nhập và dialog dùng lại
    pages/             # Khung danh sách và chi tiết nhận cấu hình từ nghiệp vụ
    model/             # Chọn, sắp xếp dữ liệu và đọc trạng thái từ URL
    validation/        # Quy tắc chung cho số, chuỗi và ngày giờ
    constants/         # Nhãn hiển thị
    format/            # Định dạng giá trị
    forms/             # Tạo cấu hình trường và nối schema với form
    types/             # Kiểu dữ liệu cho phần dùng chung
  navigation.ts        # Tiêu đề menu, không chứa schema hoặc màn hình
```

Các module nghiệp vụ có cùng cách tổ chức API, cấu hình, schema, kiểu dữ liệu và trang như `stations/`. Mỗi trang danh sách và chi tiết được tải riêng khi truy cập route. Khi sửa trường nhập của tài xế, thay đổi nằm trong `drivers/module.ts` và `drivers/schema.ts`.

Phần `shared/` nhận API và cấu hình từ module đang sử dụng. Nó không import ngược màn hình hoặc cấu hình của từng nghiệp vụ. Menu và header chỉ đọc `navigation.ts`; ESLint kiểm tra các ranh giới này.

Các phần ngoài Auth sử dụng `@/features/auth`; code nội bộ Auth import trực tiếp các file cùng module. HTTP dùng chung ở `src/api/`, còn API nghiệp vụ nằm trong feature tương ứng. Các bộ kiểm thử và tài liệu chi tiết được giữ local theo `.gitignore`.

## Kiểm tra

```bash
npm run check
```

Lệnh này chạy TypeScript, ESLint trên toàn bộ source, Prettier, unit/component test và kiểm tra build ngay trên máy. Dùng `npm run format` để định dạng mã.

Bộ Playwright cục bộ trong `e2e/` dùng Chrome và stack FUTA thử nghiệm có seed trên MySQL. Mặc định ứng dụng ở `http://127.0.0.1:5173` và Gateway thử ở `http://127.0.0.1:18080`. Có thể đặt `FUTA_AUDIT_APP` và `FUTA_AUDIT_GATEWAY` theo hai địa chỉ loopback đang chạy. Suite tạo dữ liệu kiểm thử qua các API thật, gồm tài khoản, trạm và giao dịch thanh toán mô phỏng. Các tệp test và cấu hình runner tuân theo quy tắc ignore hiện tại của frontend.

```bash
FUTA_AUDIT_LOCAL=1 npm run test:e2e
```

Dùng `npm run test:preview` cùng các biến trên để chạy suite với bản build đã được phục vụ bởi Vite Preview. Gateway local mặc định cho phép origin cổng 5173. Script cũ `test:transport-live` và `test:api` cần các tệp runner H2 và Postman simulation cục bộ được liệt kê trong `package.json`.

## Kiểm tra bản build tại local

```bash
npm run build
npm run preview
```

`build` tạo thư mục `dist/`; `preview` mở bản build tại http://127.0.0.1:4173. Nếu cần kiểm tra API trong bản build, đặt URL Gateway trước khi build. Ví dụ trong PowerShell:

```powershell
$env:VITE_API_BASE_URL = "http://localhost:8080"
npm run build
npm run preview
```

Khởi động lại preview sau khi build lại.

## Phạm vi tích hợp

- Form quên mật khẩu gửi email theo DTO Auth. Gửi thư và mở link đặt lại cần cấu hình email trên backend.
- Tài khoản Google chưa có mật khẩu có thể tạo mật khẩu đầu tiên. Tích hợp Google cần cấu hình client ID tương ứng trên frontend và Auth.
- Frontend dùng guard để điều hướng. Gateway và service đích kiểm tra JWT, quyền theo vai trò và quyền đối với dữ liệu.
- Danh sách quản trị hỗ trợ tìm kiếm, lọc và phân trang. Danh sách chuyến dùng endpoint phân trang của Transport.
- Màn phát hành vé và hoàn tiền hỗ trợ mô phỏng trên backend local. Các nút điền sẵn tài khoản mẫu và duyệt thử vé tài xế xuất hiện ở chế độ Vite dev.
