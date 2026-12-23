import { defineConfig, loadEnv } from 'vite'
import { existsSync } from 'node:fs'
import path from 'path'
import createVitePlugins from './vite/plugins'

// 只引用指定的两张图片，素材目录不作为静态资源目录发布。
function brandAsset(filenames, fallback) {
  for (const filename of filenames) {
    const local = path.resolve(__dirname, '../Picture/08_UI资料', filename)
    if (existsSync(local)) return local
  }
  return path.resolve(__dirname, fallback)
}

// https://vitejs.dev/config/
export default defineConfig(({ mode, command }) => {
  const env = loadEnv(mode, process.cwd())
  const baseUrl = env.VITE_API_TARGET || 'http://127.0.0.1:8081'
  return {
    base: '/',
    plugins: createVitePlugins(env, command === 'build'),
    resolve: {
      // https://cn.vitejs.dev/config/#resolve-alias
      alias: {
        '@care-logo': brandAsset(['favicon.ico', 'favicon.png'], 'src/assets/logo/logo.png'),
        '@care-background': brandAsset(['background-login.jpg'], 'src/assets/images/login-background.jpg'),
        // 设置路径
        '~': path.resolve(__dirname, './'),
        // 设置别名
        '@': path.resolve(__dirname, './src')
      },
      // https://cn.vitejs.dev/config/#resolve-extensions
      extensions: ['.mjs', '.js', '.ts', '.jsx', '.tsx', '.json', '.vue']
    },
    // 打包配置
    build: {
      // https://vite.dev/config/build-options.html
      sourcemap: command === 'build' ? false : 'inline',
      outDir: 'dist',
      assetsDir: 'assets',
      chunkSizeWarningLimit: 2000,
      rollupOptions: {
        output: {
          chunkFileNames: 'static/js/[name]-[hash].js',
          entryFileNames: 'static/js/[name]-[hash].js',
          assetFileNames: 'static/[ext]/[name]-[hash].[ext]'
        }
      }
    },
    // vite 相关配置
    server: {
      port: Number(env.VITE_PORT || 5173),
      host: '127.0.0.1',
      strictPort: true,
      proxy: {
        // https://cn.vitejs.dev/config/#server-proxy
        '/dev-api/ws/alerts': {
          target: baseUrl,
          ws: true,
          rewrite: (p) => p.replace(/^\/dev-api/, '')
        },
        '/dev-api': {
          headers: { 'X-Forwarded-Prefix': '/dev-api' },
          target: baseUrl,
          changeOrigin: true,
          rewrite: (p) => p.replace(/^\/dev-api/, '')
        },
        // springdoc proxy
        '^/v3/api-docs/(.*)': {
          target: baseUrl,
          changeOrigin: true,
        }
      }
    },
    css: {
      postcss: {
        plugins: [
          {
            postcssPlugin: 'internal:charset-removal',
            AtRule: {
              charset: (atRule) => {
                if (atRule.name === 'charset') {
                  atRule.remove()
                }
              }
            }
          }
        ]
      }
    }
  }
})
