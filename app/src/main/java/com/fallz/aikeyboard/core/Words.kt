package com.fallz.aikeyboard.core

/** Kamus bawaan, kira-kira diurutkan dari yang paling sering dipakai. Tambah sesukanya. */
object Words {

    private val indonesian = """
yang di dan aku kamu itu ini ke ada gak tidak bisa mau dari untuk sama ya udah sudah aja saja kalau kalo lagi
dengan apa dia kita juga gue lo gua lu nggak enggak ga belum masih banget kok sih deh dong nih tuh kan kayak
seperti jadi akan atau tapi tetapi karena soalnya buat pada dalam oleh mereka kami saya anda kalian beliau
orang hari sekarang nanti besok kemarin tadi dulu baru pernah sering selalu jarang kadang mungkin pasti harus
boleh perlu ingin suka tahu tau lihat liat dengar bilang kata tanya jawab minta tolong coba kasih beri ambil
pergi datang pulang balik masuk keluar naik turun jalan lari duduk berdiri tidur bangun makan minum mandi
kerja belajar baca tulis main nonton beli jual bayar kirim terima kasih selamat pagi siang sore malam maaf
permisi halo hai iya oke siap sip baik bagus mantap keren asik seru lucu aneh gampang mudah susah sulit
cepat lambat besar kecil banyak sedikit semua setiap beberapa lain lainnya sendiri bersama bareng cuma hanya
paling lebih kurang sangat sekali terlalu cukup agak hampir langsung sebentar dulu lalu terus kemudian
sebelum sesudah setelah sampai hingga sejak selama ketika saat waktu jam menit detik minggu bulan tahun
rumah sekolah kampus kantor toko pasar warung jalanan kota desa negara dunia tempat kamar dapur sini situ
sana mana kemana dimana darimana siapa kapan kenapa mengapa gimana bagaimana berapa apakah adalah ialah
yaitu yakni bahwa agar supaya biar walaupun meskipun namun sedangkan sementara jika bila maka sehingga
ayah ibu bapak mama papa kakak adik anak cucu nenek kakek om tante paman bibi saudara keluarga teman temen
sahabat pacar istri suami guru dosen murid siswa mahasiswa bos karyawan pak bu mas mbak bang kak dek
uang duit harga gratis murah mahal diskon promo ongkir transfer rekening saldo pulsa paket pesan pesanan
barang stok ready order alamat nomor nama foto video gambar file dokumen data link email akun password
telepon telpon chat grup group status story kabar berita info informasi jadwal acara rapat meeting tugas
ujian nilai kelas kuliah skripsi laporan proposal surat izin cuti lembur gaji proyek project tim klien
masalah solusi cara contoh alasan tujuan rencana hasil proses sistem aplikasi program fitur tombol layar
keyboard internet sinyal kuota baterai charger laptop komputer hape ponsel motor mobil bus kereta pesawat
kapal sepeda ojek parkir bensin macet hujan panas dingin cuaca banjir sakit sehat obat dokter klinik capek
cape lelah ngantuk lapar haus kenyang senang seneng sedih marah kesal kesel takut khawatir bingung kaget
malu bangga kangen rindu sayang cinta benci bosan bosen santai sibuk kosong penuh benar bener salah betul
memang emang banyakan begitu begini gitu gini segini segitu tersebut sebuah seorang satu dua tiga empat lima
enam tujuh delapan sembilan sepuluh puluh ratus ribu juta miliar pertama kedua terakhir awal akhir depan
belakang samping atas bawah tengah kanan kiri dekat jauh antara luar dalamnya hati kepala mata telinga
hidung mulut gigi tangan kaki perut badan tubuh rambut wajah muka suara napas darah kulit tulang
air nasi ayam ikan daging telur sayur buah roti mie bakso soto sate gorengan sambal kopi teh susu es jus
gula garam minyak beras kue enak pedas manis asin asam pahit segar
merah biru hijau kuning hitam putih abu coklat ungu pink oranye
senin selasa rabu kamis jumat sabtu minggu januari februari maret april mei juni juli agustus september
oktober november desember
melakukan membuat memberikan mengatakan menjadi memiliki mempunyai menggunakan memakai mendapatkan dapat
mengambil melihat mendengar membaca menulis membeli menjual membayar mengirim menerima mencari menemukan
membawa menunggu nunggu menjawab bertanya meminta membantu bantu bekerja berjalan berlari berbicara ngomong
bicara bermain berangkat berhenti bertemu ketemu berpikir pikir mikir merasa rasa mengerti ngerti paham
memahami mengingat ingat lupa mencoba memilih pilih membuka buka menutup tutup memulai mulai selesai
menyelesaikan melanjutkan lanjut mengubah ubah menambah tambah menghapus hapus menyimpan simpan mengecek cek
memeriksa memastikan menghubungi hubungi mengabari kabarin menjelaskan jelasin mengingatkan ingetin
menyiapkan siapin memperbaiki perbaiki merapikan rapikan mengantar antar jemput mengajak ajak menonton
memasak masak mencuci cuci membersihkan bersih-bersih olahraga liburan jalan-jalan hati-hati sama-sama
kira-kira tiba-tiba pelan-pelan masing-masing baik-baik macam-macam lama-lama jangan-jangan mudah-mudahan
semoga insyaallah alhamdulillah aamiin assalamualaikum waalaikumsalam
penting sebenarnya sebetulnya sepertinya kayaknya kelihatannya biasanya akhirnya pokoknya maksudnya
misalnya soalnya makanya katanya rasanya intinya artinya harusnya mestinya untungnya sayangnya
gimana kenapa ntar entar bentar doang mulu melulu bgt yg dgn utk tdk blm udh sdh jgn krn
nggak gausah gapapa gpp wkwk haha hehe anjir parah gokil santuy mager gabut baper kepo
jangan bukan tanpa punya pake pakai taruh naruh cariin beliin bikin bikinin ngasih nanya nyari nulis
ngirim nelpon ngechat bales balas lupain tungguin temenin anterin jemputin kabari infoin konfirmasi
""".trimIndent()

    private val english = """
the be to of and a in that have I it for not on with he as you do at this but his by from they we say her
she or an will my one all would there their what so up out if about who get which go me when make can like
time no just him know take people into year your good some could them see other than then now look only
come its over think also back after use two how our work first well way even new want because any these give
day most us is are was were been has had did does thanks thank please sorry hello welcome okay yes maybe
today tomorrow yesterday morning night week month meeting schedule send sent check update info file link
email message call chat phone great nice awesome sure fine cool love really very much more here where why
should must might need help let still already soon later before again always never sometimes together
everyone someone anything something nothing question answer problem solution project team company order
price free download upload login password account address number name photo video
""".trimIndent()

    val all: List<String> by lazy {
        (indonesian.split(Regex("\\s+")) + english.split(Regex("\\s+")))
            .filter { it.length > 1 }
            .distinct()
    }

    val nextWords: Map<String, List<String>> = mapOf(
        "selamat" to listOf("pagi", "malam"),
        "terima" to listOf("kasih"),
        "sama" to listOf("aku", "kamu"),
        "aku" to listOf("mau", "udah"),
        "kamu" to listOf("lagi", "udah"),
        "gue" to listOf("mau", "udah"),
        "lagi" to listOf("apa", "di"),
        "apa" to listOf("kabar", "aja"),
        "mau" to listOf("ke", "tanya"),
        "udah" to listOf("makan", "sampai"),
        "sudah" to listOf("di", "selesai"),
        "belum" to listOf("bisa", "tahu"),
        "tidak" to listOf("bisa", "ada"),
        "gak" to listOf("bisa", "ada"),
        "bisa" to listOf("minta", "bantu"),
        "minta" to listOf("tolong", "maaf"),
        "mohon" to listOf("maaf", "bantuannya"),
        "jangan" to listOf("lupa"),
        "sampai" to listOf("jumpa", "ketemu"),
        "di" to listOf("rumah", "mana"),
        "ke" to listOf("rumah", "mana"),
        "thank" to listOf("you"),
        "good" to listOf("morning", "night")
    )
}
