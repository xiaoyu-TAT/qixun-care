import { inputComponents, selectComponents, layoutComponents } from '@/utils/generator/config'
import { photos } from '@/views/nursing/checkIn/fields'

export function admissionTemplate(clone) {
  const available = [...inputComponents, ...selectComponents, ...layoutComponents]
  const component = icon => clone(available.find(item => item.tagIcon === icon))
  function field(icon, label, vModel, options = {}) {
    const base = component(icon)
    if (base.placeholder) base.placeholder = (icon === 'date' ? '请选择' : '请输入') + label
    return { ...base, span: 12, label, vModel, ...options }
  }
  function row(...children) {
    return { ...component('row'), span: 24, children }
  }

  const images = photos.map(photo => ({
    ...clone({ tag: 'image-upload', tagIcon: 'upload', label: photo.title }),
    span: 12, vModel: photo.field, category: photo.category, required: false, regList: []
  }))
  return [
    row(field('input', '老人姓名', 'name', { maxlength: 50 }),
      field('input', '身份证号', 'idCardNo', { maxlength: 18 })),
    row(field('date', '出生日期', 'birthday'),
      field('input', '年龄', 'age', { maxlength: 3 })),
    row(field('radio', '性别', 'sex', {
      defaultValue: null, options: [{ label: '男', value: 1 }, { label: '女', value: 0 }]
    }), field('input', '联系方式', 'phone', { maxlength: 20 })),
    row(field('textarea', '家庭住址', 'address', { maxlength: 255, 'show-word-limit': true }), images[0]),
    row(images[1], images[2])
  ]
}
