import request from '@/utils/request'

export function listFloor() {
  return request({ url: '/elder/floor/list', method: 'get' })
}

export function getRoomBedList(floorId) {
  return request({ url: '/elder/room/getRoomsByFloorId/' + floorId, method: 'get' })
}

export const listSmartFloors = () => request({ url: '/elder/floor/getAllFloorsWithDevice' })
export const listSmartRooms = id => request({ url: '/elder/room/getRoomsWithDeviceByFloorId/' + id })

export function saveFacility(kind, data) {
  return request({ url: '/elder/' + kind, method: data.id ? 'put' : 'post', data })
}

export function deleteFacility(kind, id) {
  return request({ url: '/elder/' + kind + '/' + id, method: 'delete' })
}

export function getFloorBed(status) {
  return request({ url: '/elder/floor/getRoomAndBedByBedStatus/' + status, method: 'get' })
}

export function getRoomPrice(roomId) {
  return request({ url: '/elder/room/one/' + roomId, method: 'get' })
}
