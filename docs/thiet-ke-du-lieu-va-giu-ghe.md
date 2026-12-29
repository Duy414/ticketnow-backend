# Thiết kế dữ liệu và luồng giữ ghế

Dự án ticketnow, hệ thống đặt vé sự kiện trực tuyến có chọn ghế.

Hai nguyên tắc chính của thiết kế:

- **Redis giữ chỗ tạm 10 phút, MySQL quyết định ghế đã bán.** Bảng `tickets` có `UNIQUE(event_seat_id)`, nên một ghế không thể có hai vé dù Redis mất dữ liệu.
- **Tiền đã về thì luôn có kết cục rõ ràng:** cấp đủ vé, hoặc chờ hoàn tiền. Không có đơn nào mất tiền mà không được xử lý.

Mục lục: [1. ERD](#1-erd) · [2. Trạng thái ghế](#2-trạng-thái-ghế) · [3. Trạng thái đơn](#3-trạng-thái-đơn) · [4. Trạng thái vé](#4-trạng-thái-vé) · [5. Luồng giữ ghế](#5-luồng-giữ-ghế) · [6. Thanh toán, thanh toán trễ và hoàn tiền](#6-thanh-toán-thanh-toán-trễ-và-hoàn-tiền) · [7. Mã chức năng](#7-mã-chức-năng)

Các sơ đồ vẽ bằng draw.io, bản gốc để chỉnh sửa: [so-do-ticketnow.drawio](so-do/so-do-ticketnow.drawio).

## 1. ERD

Hệ thống có 3 service, mỗi service một database riêng, tổng cộng 17 bảng. Service không truy vấn database của nhau.

Ký hiệu: PK là khóa chính, FK là khóa ngoại, UK là giá trị duy nhất. Ở đầu đường nối, hai gạch là "đúng một", vòng tròn là "có thể không có", chân chim là "nhiều". Hình bỏ hai cột `created_at` và `updated_at` cho gọn.

### 1.1. ticketnow_account

![ERD ticketnow_account](so-do/1-erd-account.png)

### 1.2. ticketnow_event

![ERD ticketnow_event](so-do/2-erd-event.png)

### 1.3. ticketnow_booking

![ERD ticketnow_booking](so-do/3-erd-booking.png)

`event_seats`, `tickets` và `check_in_logs` cũng có khóa ngoại `event_id` trỏ về `sale_events`. Hình bỏ các đường này cho dễ nhìn.

### 1.4. Liên kết giữa các service

Các liên kết này không có khóa ngoại vì nằm ở hai database khác nhau.

| Cột ở booking-service | Trỏ tới | Cách có dữ liệu |
|---|---|---|
| `sale_events.id`, `sale_sections.id`, `event_seats.id` | `events`, `event_sections`, `seats` | event-service gửi sang khi mở bán, giữ nguyên id |
| `orders.user_id` | `users.id` | Lấy từ JWT |
| `tickets.checked_in_by`, `check_in_logs.staff_id`, `payments.refunded_by` | `users.id` | Lấy từ JWT |

### 1.5. Ràng buộc quan trọng

| Ràng buộc | Tác dụng |
|---|---|
| `tickets`: `UNIQUE(event_seat_id)` | Một ghế có tối đa một vé |
| `tickets`: `UNIQUE(ticket_code)` | Mã vé không trùng |
| `payments`: `UNIQUE(txn_ref)` | Mỗi lần thanh toán có một mã riêng |
| `orders`: duy nhất theo sự kiện và người dùng, chỉ tính đơn PENDING_PAYMENT | Mỗi người một lượt giữ đang mở cho mỗi sự kiện |
| `order_items`: `UNIQUE(order_id, event_seat_id)` | Ghế không lặp trong một đơn |

### 1.6. Dữ liệu trong Redis

| Khóa | Giá trị | Tự xóa sau |
|---|---|---|
| `hold:{eventId}:seat:<seatId>` | mã đơn | 10 phút |
| `hold:{eventId}:user:<userId>` | mã đơn | 10 phút |

## 2. Trạng thái ghế

Trạng thái ghế không lưu thành một cột mà được suy ra, xét lần lượt từ trên xuống:

| Thứ tự | Điều kiện | Trạng thái |
|---|---|---|
| 1 | Có dòng trong `tickets` | Đã bán (SOLD) |
| 2 | `event_seats.is_blocked = true` | Không bán (BLOCKED) |
| 3 | Có khóa trong Redis | Đang giữ (HELD) |
| 4 | Còn lại | Trống (AVAILABLE) |

![Trạng thái ghế](so-do/4-trang-thai-ghe.png)

- Ghế đang giữ hoặc đã bán không khóa được.
- Khi sự kiện bị hủy, vé chuyển sang CANCELLED nhưng dòng vé vẫn còn, nên ghế không được bán lại.

## 3. Trạng thái đơn

![Trạng thái đơn](so-do/5-trang-thai-don.png)

| Trạng thái | Ý nghĩa |
|---|---|
| PENDING_PAYMENT | Đang giữ ghế, chờ thanh toán |
| PAID | Đã trả tiền và đã có vé |
| EXPIRED | Quá 10 phút chưa trả tiền |
| CANCELLED | Khách hủy lượt giữ, hoặc sự kiện bị hủy khi chưa trả tiền |
| REFUND_PENDING | Đã nhận tiền nhưng không giao vé được, chờ hoàn |
| REFUNDED | Quản trị viên đã xác nhận hoàn tiền |

Thanh toán thất bại không đổi trạng thái đơn. Khách được thử lại đến khi hết 10 phút.

## 4. Trạng thái vé

![Trạng thái vé](so-do/6-trang-thai-ve.png)

- Vé chỉ được tạo khi đơn chuyển sang PAID. Đơn chờ hoàn tiền vì mất ghế không có vé nào.
- Soát vé là một câu lệnh có điều kiện "đúng sự kiện và còn VALID". Hai nhân viên nhập cùng lúc thì chỉ một người thành công.
- Vé đã dùng giữ nguyên USED để không mất lịch sử vào cổng.

## 5. Luồng giữ ghế

![Luồng giữ ghế](so-do/7-luong-giu-ghe.png)

- **Tất cả hoặc không ghế nào:** một đoạn lệnh Lua kiểm tra rồi khóa mọi ghế cùng lúc, không ai chen vào giữa được.
- **Khóa trước, kiểm tra MySQL sau:** nếu làm ngược lại, ghế có thể vừa được bán xong giữa hai bước.
- **Redis lỗi:** từ chối giữ ghế (503), không cho đi tiếp.
- **Hết 10 phút:** Redis tự xóa khóa. Một tác vụ chạy định kỳ đổi đơn sang EXPIRED và báo ghế trống qua WebSocket.

## 6. Thanh toán, thanh toán trễ và hoàn tiền

Chỉ kết quả VNPay gửi thẳng về server (IPN), hoặc kết quả đối soát, mới đổi trạng thái đơn. Trang kết quả trên trình duyệt chỉ để hiển thị.

![Luồng thanh toán, thanh toán trễ và hoàn tiền](so-do/8-thanh-toan-hoan-tien.png)

### 6.1. Các trường hợp

| # | Trường hợp | Đơn | Giao dịch | Vé |
|---|---|---|---|---|
| 1 | Trả đúng hạn, đủ ghế | PAID | SUCCESS | Cấp đủ |
| 2 | Thanh toán thất bại hoặc khách bấm hủy ở VNPay | Giữ PENDING_PAYMENT đến hết hạn | FAILED | Không |
| 3 | **Tiền về trễ, ghế còn trống đủ** | EXPIRED hoặc CANCELLED thành PAID | SUCCESS | Cấp đủ |
| 4 | **Tiền về trễ, mất ít nhất một ghế** | REFUND_PENDING | REFUND_PENDING (SEAT_LOST) | Không cấp vé nào |
| 5 | **Tiền về sau khi sự kiện đã hủy** | REFUND_PENDING | REFUND_PENDING (EVENT_CANCELLED) | Không |
| 6 | **Sự kiện hủy sau khi đã trả tiền** | PAID thành REFUND_PENDING | REFUND_PENDING (EVENT_CANCELLED) | CANCELLED |
| 7 | **Trả tiền hai lần cho một đơn** | Giữ PAID | Giao dịch sau REFUND_PENDING (DUPLICATE_PAYMENT) | Không cấp thêm |
| 8 | VNPay gửi lặp cùng một kết quả | Không đổi | Không đổi | Không cấp thêm |
| 9 | Quản trị viên xác nhận đã hoàn (trường hợp 4, 5, 6) | REFUNDED | REFUNDED | Không đổi |

Ghi chú:

- Trường hợp 3 cũng coi là mất ghế nếu ghế đang được người khác giữ, dù họ chưa trả tiền.
- Trường hợp 7 khi hoàn xong chỉ giao dịch sau chuyển sang REFUNDED, đơn vẫn là PAID.
- Hoàn tiền do quản trị viên thực hiện và xác nhận trên hệ thống, không gọi API hoàn tiền tự động.

### 6.2. Vì sao không bán trùng ghế

Cấp vé, đổi trạng thái đơn, đổi trạng thái giao dịch và ghi email chờ gửi nằm trong cùng một transaction. Nếu một ghế đã có vé khác, `UNIQUE(event_seat_id)` báo lỗi và cả transaction bị hủy, không có đơn nào nhận vé dở dang. Sau đó một transaction mới chuyển đơn sang REFUND_PENDING.

Đã thử các ràng buộc trên MySQL 8.0.46 (thử ở mức database, chưa có Redis và code nghiệp vụ):

| Tình huống | Kết quả |
|---|---|
| 200 đơn cùng thêm vé cho một ghế | 1 thành công, 199 bị chặn |
| 20 kết quả VNPay giống nhau xử lý song song | Cấp vé đúng 1 lần |
| 50 lần soát cùng một vé cùng lúc | 1 lần cho vào |

## 7. Mã chức năng

Đã rà file "Danh sach chuc nang du an dat ve.xlsx": 39 chức năng có 39 mã khác nhau, không có mã trùng. 8 yêu cầu phi chức năng dùng mã riêng PC01 đến PC08.

| Nhóm | Mã | Số lượng |
|---|---|---|
| Tài khoản và phân quyền | TK01 đến TK05 | 5 |
| Xem sự kiện | SK01 đến SK03 | 3 |
| Quản lý sự kiện | QS01 đến QS04 | 4 |
| Sơ đồ ghế và giá vé | GH01 đến GH03 | 3 |
| Chọn ghế và đặt vé | DV01 đến DV07 | 7 |
| Thanh toán và hoàn tiền | TT01 đến TT05 | 5 |
| Đơn hàng và vé điện tử | VE01 đến VE05 | 5 |
| Soát vé trên web | SV01 đến SV03 | 3 |
| Thống kê và giám sát | BC01 đến BC04 | 4 |
| **Tổng** | | **39** |

Chức năng liên quan trong tài liệu này: GH03 (khóa ghế), DV01 đến DV07 (giữ ghế), TT01 đến TT04 (thanh toán, hoàn tiền), VE01 và VE02 (phát hành, gửi vé), SV01 (soát vé), QS03 (hủy sự kiện).
