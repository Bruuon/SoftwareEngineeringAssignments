import request from '@/utils/request'

export const uploadImage = (file) => {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/files/images', formData)
}
