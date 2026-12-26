# Nhật ký (Kotlin + Jetpack Compose)

## Chạy app
1. Android Studio Ladybug (2024.2) trở lên → File ▸ Open ▸ chọn thư mục `NhatKy`.
2. Đợi Gradle sync (cần JDK 17 – Android Studio có sẵn).
3. Cắm điện thoại / mở emulator (Android 9+, API 28) → Run.
4. Icon app là Adaptive Icon vector (có cả bản đơn sắc cho Android 13+), nằm ở `res/drawable/ic_launcher_*.xml`.

## Tính năng
- Viết nhanh: ô nhập dưới cùng → gõ chữ hoặc bấm mic (tiếng Việt) → bấm gửi. Giờ lưu = giờ hiện tại.
- Nút bảng màu (trái ô nhập) mở màn soạn đầy đủ: chọn màu nền hoặc ảnh bất kỳ trong máy làm nền.
- Nút ⇅ trên thanh tiêu đề: sắp xếp Mới nhất / Cũ nhất / Ngẫu nhiên (chọn lại Ngẫu nhiên để xáo trộn). Mỗi lần đổi lọc hoặc sắp xếp, danh sách cuộn lên đầu.
- Bài đã ghim nằm trong mục "📌 Đã ghim" ở đầu danh sách, hiển thị thẻ rộng hết chiều ngang, không có đường kẻ timeline bên trái.
- Mỗi bài hiện số chữ và số lần đã sửa. Nút ghim (📌) trên bài hoặc trong màn soạn: bài ghim luôn nằm đầu danh sách.
- Hashtag tâm trạng đầy đủ kiểu Facebook (~50 mục: tuyệt vời, có động lực, kiệt sức, phấn khích, biết ơn, hoài niệm...; 12 mục đầu hiện sẵn, nút "Xem tất cả" để mở hết) (#vui_vẻ, #buồn, #phẫn_nộ...): chạm chip khi viết/sửa hoặc tự gõ #hashtag; thanh lọc ở đầu timeline.
- Bài dài chỉ hiện tối đa 20 chữ trên timeline (kèm "xem thêm"); chạm vào để đọc đầy đủ ở chế độ xem.
- Giới hạn mỗi bài: 50 ảnh, 10 video, mỗi video tối đa 300 MB (tệp vượt giới hạn bị bỏ qua kèm thông báo).
- Màn xem: nhiều ảnh hiện dạng lưới kiểu Facebook (1-5+ ảnh, ô cuối "+N"); chạm ảnh để mở trình xem toàn màn hình: vuốt hoặc bấm ‹ › để chuyển ảnh trong cùng bài, chụm 2 ngón hoặc chạm đúp để phóng to/thu nhỏ.
- Video trong màn xem: thẻ kiểu Facebook (khung đầu + ▶ + thời lượng); chạm để mở trình phát toàn màn hình: tua, ±10 giây (chạm đúp trái/phải), video trước/sau, tốc độ 0.5x / 1x / 1.5x / 2x.
- Bài viết bảo mật: bật công tắc "Bảo mật bằng mật khẩu" khi sửa bài. Nội dung được mã hoá AES-256-GCM (khoá sinh từ mật khẩu bằng PBKDF2); timeline vẫn hiện bài nhưng chỉ có ổ khóa, chạm vào và nhập mật khẩu mới đọc được. Mỗi bài có mật khẩu riêng, quên mật khẩu thì không đọc lại được. Bài đã mở tự khoá lại khi rời app quá 60 giây.
- Mở bài bảo mật bằng vân tay: khi nhập đúng mật khẩu, tick "Dùng vân tay để mở bài này lần sau" rồi quét vân tay 1 lần để bật. Lần sau chạm bài sẽ quét vân tay (có nút "Nhập mật khẩu" để dùng mật khẩu). Mật khẩu được cất trong Android Keystore, chỉ dùng được sau khi quét vân tay; đổi mật khẩu hoặc thêm vân tay mới thì phải bật lại.
- Đính kèm ảnh/video (nhiều tệp) khi viết/sửa bài; chỉ hiện ở màn xem chi tiết và màn sửa, không hiện trên timeline. Có trong file sao lưu .zip.
- Đầu timeline có dòng "Tổng cộng N bài viết" (tính cả bài bảo mật, không tính bài trong thùng rác; khi đang lọc hashtag có thêm số bài khớp).
- Thẻ bài trên timeline có biểu tượng 🖼 (số ảnh) và 🎥 (số video) ở cuối thẻ nếu bài có đính kèm; ảnh/video thật chỉ hiện ở màn xem và màn sửa. Bài bảo mật không hiện biểu tượng này.
- Kéo xuống gần cuối danh sách: hiện vòng quay "đang tải", tải xong mới hiện thêm 10 bài tiếp theo.
- Timeline gom theo ngày. Chạm một bài để XEM (chỉ đọc), rồi bấm nút "Sửa bài viết" để sửa; Back ở màn sửa tự lưu và quay lại màn xem.
- Xoá bài = chuyển vào Thùng rác (menu ⋮ ▸ Thùng rác): khôi phục được, tự xoá vĩnh viễn sau 30 ngày.
- Menu ⋮ ▸ Xuất / Nhập .zip. Hộp thoại chọn file của Android cho phép chọn "Bộ nhớ trong" hoặc
  "Drive" – không cần API key hay đăng nhập riêng trong app.

## Định dạng backup
`diary.json` + `images/*.jpg`. Nhập là gộp: bài trùng id bị ghi đè, bài mới được thêm.
