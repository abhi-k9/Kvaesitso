import { existsSync } from 'node:fs'
import { defineConfig } from 'vitepress'
import { UserGuideSidebar } from '../docs/user-guide/sidebar.ts'
import { DeveloperGuideSidebar } from '../docs/developer-guide/sidebar.ts'
import { ContributorGuideSidebar } from '../docs/contributor-guide/sidebar.ts'

const base = process.env.DOCS_BASE || '/'
const hasReference = existsSync(new URL('../public/reference/index.html', import.meta.url))
export default defineConfig({
  title: 'Kvaesitso (abhi-k9 fork)',
  base,
  description: 'A search-focused, free and open source launcher for Android',
  themeConfig: {
    hasReference,
    logo: '/icon.png',
    nav: [
      { text: 'User Guide', link: '/docs/user-guide/' },
      { text: 'Developer Guide', link: '/docs/developer-guide/' },
      ...(hasReference ? [{ text: 'SDK Reference', link: '/reference/index.html', target: '_blank' }] : []),
      { text: 'Contributor Guide', link: '/docs/contributor-guide/' },
    ],

    sidebar: {
      '/docs/user-guide/': UserGuideSidebar,
      '/docs/developer-guide/': DeveloperGuideSidebar,
      '/docs/contributor-guide/': ContributorGuideSidebar,
    },

    socialLinks: [
      { icon: 'github', link: 'https://github.com/abhi-k9/Kvaesitso' },
    ],
    search: {
      provider: 'local',
    },
    editLink: {
      pattern: 'https://github.com/abhi-k9/Kvaesitso/edit/main/docs/:path',
    },
  },
  head: [['link', { rel: 'icon', href: base + 'icon.png' }]],
})
