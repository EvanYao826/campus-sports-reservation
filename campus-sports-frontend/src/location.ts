interface Position { latitude:number; longitude:number; accuracy:number }

// 仅由用户点击触发。浏览器等待授权时不一定计入定位超时。
export function currentPosition():Promise<Position> {
  return new Promise((resolve,reject)=>{
    if (!window.isSecureContext) return reject(Error('请用 HTTPS 或 localhost 打开页面'))
    if (!navigator.geolocation) return reject(Error('当前浏览器不支持定位'))
    const timeout=window.setTimeout(()=>reject(Error('等待定位超时，请确认浏览器已允许定位')),20000)
    navigator.geolocation.getCurrentPosition(({coords})=>{
      window.clearTimeout(timeout)
      const {latitude,longitude,accuracy}=coords
      if (!Number.isFinite(accuracy) || accuracy<=0) return reject(Error('设备未提供有效定位精度，请重新定位'))
      resolve({latitude,longitude,accuracy})
    },error=>{
      window.clearTimeout(timeout)
      reject(Error(error.code===1 ? '请在浏览器中允许位置权限后重试'
        : error.code===3 ? '定位超时，请到开阔处重试' : '无法获取位置，请开启设备定位后重试'))
    },{enableHighAccuracy:true,maximumAge:0,timeout:12000})
  })
}
