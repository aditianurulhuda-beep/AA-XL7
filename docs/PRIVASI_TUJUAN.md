# Privasi resolusi tujuan yang dibagikan

Saat tujuan dari Google Maps dibagikan ke aplikasi, koordinat diambil dari link
terlebih dahulu. Bila link tidak memuat koordinat, nama tempat dicari memakai
**Geocoder bawaan Android**.

Jika Geocoder bawaan tidak menemukan hasil, aplikasi melakukan satu permintaan
ke **OpenStreetMap Nominatim** (`nominatim.openstreetmap.org`) hanya untuk nama
tempat tersebut — bukan seluruh teks share atau URL. Layanan ini adalah pihak
ketiga; permintaan ini tercatat di log diagnostik aplikasi tanpa mencantumkan
URL atau isi teks share. Riwayat tujuan dan koordinatnya tetap tersimpan lokal
di `shared_prefs` ponsel, tidak dikirim ke server aplikasi.
