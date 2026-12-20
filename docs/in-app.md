<script setup>
    import { ref, onMounted } from 'vue'
    import QRCode from 'qrcode'

    const qrcode = ref(null)

    onMounted(async () => {
        qrcode.value = await QRCode.toDataURL(window.location.href)
    })

</script>

# Open settings page

Scan this code to view the linked settings page in Kvaesitso.

<img v-if="qrcode" :src="qrcode" alt="Settings page QR code">
