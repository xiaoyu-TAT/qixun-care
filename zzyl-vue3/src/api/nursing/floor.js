import request from '@/utils/request'

export function listFloor() {
  return request({ url: '/elder/floor/list', method: 'get' })
}

export function getRoomBedList(floorId) {
  return request({ url: '/elder/room/getRoomsByFloorId/' + floorId, method: 'get' })
}

export function saveFacility(kind, data) {
  return request({ url: '/elder/' + kind, method: data.id ? 'put' : 'post', data })
}

export function deleteFacility(kind, id) {
  return request({ url: '/elder/' + kind + '/' + id, method: 'delete' })
}
