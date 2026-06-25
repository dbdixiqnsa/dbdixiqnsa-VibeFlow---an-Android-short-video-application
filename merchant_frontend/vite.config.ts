import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'path'

export default defineConfig({
  plugins: [
    vue(),
  ],
  resolve: {
    alias: {
      '@': resolve(__dirname, 'src')
    }
  },
  server: {
    host: '0.0.0.0',  // 关键：监听所有网络接口，让frp能访问
    allowedHosts: ['serviceapp.com.cn'],
    port: 3001,
    proxy: {
      '/api': {
        target: 'http://localhost:8087',
        changeOrigin: true,
        secure: false
      }
    }
  },
  build: {
    // 启用 gzip 压缩
    compressGzip: true,
    // 配置rollup打包策略
    rollupOptions: {
      output: {
        // 分包策略：将大型依赖单独打包
        manualChunks: {
          'element-plus': ['element-plus'],
          'vendor': ['vue', 'vue-router', 'axios'],
        },
        // 拆分代码块，优化缓存
        chunkFileNames: 'js/[name]-[hash].js',
        entryFileNames: 'js/[name]-[hash].js',
        assetFileNames: '[ext]/[name]-[hash].[ext]',
      },
    },
    // 优化构建性能
    minify: 'terser',
    terserOptions: {
      compress: {
        // 移除console和debugger
        drop_console: true,
        drop_debugger: true,
      },
    },
    // 禁用源映射（生产环境）
    sourcemap: false,
  },
  // 优化依赖预构建
  optimizeDeps: {
    include: ['element-plus', 'axios', 'vue-router'],
  },
})

