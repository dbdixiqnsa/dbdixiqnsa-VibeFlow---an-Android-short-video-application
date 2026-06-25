import { authApi } from './auth'

/**
 * OSS服务相关API
 */
export const ossApi = {
  /**
   * 获取处理后的图片URL（签名URL）
   * @param url 原始OSS URL
   * @returns 处理后的URL
   */
  getProcessedImageUrl(url: string): string {
    if (!url) return ''
    // 添加时间戳参数防止浏览器缓存，每次调用都生成新的时间戳
    const separator = url.includes('?') ? '&' : '?'
    return `${url}${separator}t=${Date.now()}`
  },

  /**
   * 上传店铺头像
   * @param file 头像文件
   * @returns Promise
   */
  async uploadStoreLogo(file: File): Promise<string> {
    const formData = new FormData()
    formData.append('logo', file)

    const response = await authApi.request({
      method: 'POST',
      url: '/store/upload-logo',
      data: formData,
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    })

    return response.logoUrl
  },

  /**
   * 上传店铺横幅
   * @param file 横幅文件
   * @returns Promise
   */
  async uploadStoreBanner(file: File): Promise<string> {
    const formData = new FormData()
    formData.append('banner', file)

    const response = await authApi.request({
      method: 'POST',
      url: '/store/upload-banner',
      data: formData,
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    })

    return response.bannerUrl
  },

  /**
   * 上传营业执照
   * @param file 营业执照文件
   * @returns Promise
   */
  async uploadStoreLicense(file: File): Promise<string> {
    const formData = new FormData()
    formData.append('license', file)

    const response = await authApi.request({
      method: 'POST',
      url: '/store/upload-license',
      data: formData,
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    })

    return response.licenseUrl
  }
}