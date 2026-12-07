const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("relaxDesktop", {
  loadState: () => ipcRenderer.invoke("relax:loadState"),
  saveState: (stateObj) => ipcRenderer.invoke("relax:saveState", stateObj),
  loadBundledData: (fileName) => ipcRenderer.invoke("relax:loadBundledData", fileName),
  setThemeIcon: (themeSlug) => ipcRenderer.invoke("relax:setThemeIcon", themeSlug),
  extractSocialUrl: (rawUrl) => ipcRenderer.invoke("relax:extractSocialUrl", rawUrl),
  encodeShareBundle: (prefix, payloadObj) => ipcRenderer.invoke("relax:encodeShareBundle", prefix, payloadObj),
  decodeShareCode: (rawCode) => ipcRenderer.invoke("relax:decodeShareCode", rawCode),
  exportJsonBackup: (jsonStr) => ipcRenderer.invoke("relax:exportJsonBackup", jsonStr),
  importJsonBackup: () => ipcRenderer.invoke("relax:importJsonBackup"),
  attachTripFile: () => ipcRenderer.invoke("relax:attachTripFile"),
  pickVaultMedia: () => ipcRenderer.invoke("relax:pickVaultMedia"),
  openLocalAttachment: (filePath) => ipcRenderer.invoke("relax:openLocalAttachment", filePath),
  openExternalUrl: (url) => ipcRenderer.invoke("relax:openExternalUrl", url),
  sendEmailOtp: (email) => ipcRenderer.invoke("relax:sendEmailOtp", email),
  verifyEmailOtp: (email, code) => ipcRenderer.invoke("relax:verifyEmailOtp", email, code)
});
