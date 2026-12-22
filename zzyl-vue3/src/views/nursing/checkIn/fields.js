export const kinships = ['子女', '配偶', '亲属', '朋友', '社工', '其他']
export const photos = [
  { field: 'image', title: '一寸照片', category: 'elder-photo' },
  { field: 'idCardPortraitImg', title: '身份证人像面', category: 'identity' },
  { field: 'idCardNationalEmblemImg', title: '身份证国徽面', category: 'identity' }
]
export const fees = [
  { field: 'nursingFee', title: '护理费', locked: true },
  { field: 'bedFee', title: '床位费', locked: true },
  { field: 'deposit', title: '押金' },
  { field: 'otherFees', title: '其他费用' },
  { field: 'insurancePayment', title: '医保支付' },
  { field: 'governmentSubsidy', title: '政府补贴' }
]
export const currency = value => '¥' + Number(value || 0).toFixed(2)

export const required = label => [{ required: true, message: '请填写' + label, trigger: 'change' }]
export const phoneRule = [...required('联系电话'), { pattern: /^[+]?[0-9][0-9 -]{5,18}$/, message: '电话格式不正确', trigger: 'blur' }]
