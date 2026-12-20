import type { Theme } from 'vitepress'
import DefaultTheme from 'vitepress/theme'
import './style.css'
import './custom.css'
import 'material-symbols'
import Layout from './Layout.vue'
import SdkReference from './SdkReference.vue'

export default {
  extends: DefaultTheme,
  Layout,
  enhanceApp({ app }) {
    app.component('SdkReference', SdkReference)
  },
} satisfies Theme
