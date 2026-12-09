# Time Mark

App camera Android (Kotlin + CameraX) đóng dấu giờ, ngày, thứ và địa chỉ lên ảnh và video, không quảng cáo.

- Ảnh chụp bằng phần chụp ảnh của máy (ImageCapture, chế độ chất lượng cao nhất, cho phép độ phân giải tối đa của cảm biến).
- Zoom chuyển ống kính (.6 / 1 / 2 / 5 / 10 tùy máy), chụm 2 ngón, chạm để lấy nét.
- Đảo cam, flash (tắt / tự động / bật / luôn sáng), hẹn giờ, tỉ lệ 3:4 / 9:16 / 1:1, đường lưới.
- HDR / chụp đêm của hãng nếu máy hỗ trợ.
- Video 720p / 1080p / 4K, 30 / 60 fps, chống rung, dấu giờ chạy liên tục trong video.
- Ảnh và video lưu ở DCIM/TimeMark (xem trong Thư viện ảnh của máy).

## Build
Mỗi lần push lên nhánh `main`, GitHub Actions build file APK và đưa vào mục **Releases** (TimeMark-vN.apk).

## Cập nhật không phải gỡ app
- Không bao giờ đổi `applicationId` (com.chinh.cameragio).
- Luôn ký bằng cùng file `app/cameragio.jks` (đã có sẵn trong repo, đừng xóa).
- `versionCode` tự tăng theo số lần build trên GitHub, nên bản mới luôn cài đè được bản cũ.
