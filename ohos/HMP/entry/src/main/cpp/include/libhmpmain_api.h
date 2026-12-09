#ifndef KONAN_LIBHMPMAIN_H
#define KONAN_LIBHMPMAIN_H
#ifdef __cplusplus
extern "C" {
#endif
#ifdef __cplusplus
typedef bool            libhmpmain_KBoolean;
#else
typedef _Bool           libhmpmain_KBoolean;
#endif
typedef unsigned short     libhmpmain_KChar;
typedef signed char        libhmpmain_KByte;
typedef short              libhmpmain_KShort;
typedef int                libhmpmain_KInt;
typedef long long          libhmpmain_KLong;
typedef unsigned char      libhmpmain_KUByte;
typedef unsigned short     libhmpmain_KUShort;
typedef unsigned int       libhmpmain_KUInt;
typedef unsigned long long libhmpmain_KULong;
typedef float              libhmpmain_KFloat;
typedef double             libhmpmain_KDouble;
typedef float __attribute__ ((__vector_size__ (16))) libhmpmain_KVector128;
typedef void*              libhmpmain_KNativePtr;
struct libhmpmain_KType;
typedef struct libhmpmain_KType libhmpmain_KType;

typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Byte;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Short;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Int;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Long;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Float;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Double;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Char;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Boolean;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_Unit;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_UByte;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_UShort;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_UInt;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_kotlin_ULong;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_hmp_native_OhosAppViewModelStoreOwner;
typedef struct {
  libhmpmain_KNativePtr pinned;
} libhmpmain_kref_androidx_lifecycle_ViewModelStore;

extern libhmpmain_KInt androidx_compose_ui_arkui_ArkUIViewController_getRendererTypeId();
extern void* hmpComposeDemo(void* env);
extern const char* hmpDaoSelfTest(const char* dbDir);
extern const char* hmpDbSelfTest(const char* dbDir);
extern const char* hmpAvSessionSelfTest();
extern const char* hmpPlatformBridgeSelfTest();
extern const char* hmpHello();
extern const char* hmpStart(const char* filesDir, const char* tzId, const char* lang);
extern const char* hmpTakeRequest();
extern const char* hmpPostRequest(const char* token, const char* payloadJoined);
extern const char* hmpPostImportProgress(const char* token, int done, int total);
extern const char* hmpPostImportResult(const char* token, int selected, int copied, int skipped, int failed, const char* pathsJoined, const char* errorsJoined);
extern const char* hmpPlatformSelfTest();
extern const char* hmpPlaybackControllerSelfTest();
extern const char* hmpPlaybackSelfTest(const char* path);
extern const char* hmpProbeHuks();
extern const char* hmpProbeTimezone();
extern const char* hmpScanLibrary();
extern const char* hmpScanSelfTest();
extern void InitJsRenderNodeContext(void* env, void* nodeConstructor, void* statusModifyConstructor, libhmpmain_KDouble ratio, libhmpmain_KBoolean fixed);
extern void androidx_compose_ui_arkui_ArkUIViewController_aboutToAppear(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_aboutToDisappear(void* controllerRef);
extern libhmpmain_KLong androidx_compose_ui_arkui_ArkUIViewController_acquireLifecycleLimit(void* controllerRef, libhmpmain_KInt maxStateOrdinal);
extern void androidx_compose_ui_arkui_ArkUIViewController_cancelSyncRefresh(void* controllerRef, libhmpmain_KInt refreshId);
extern libhmpmain_KBoolean androidx_compose_ui_arkui_ArkUIViewController_dispatchComposeKeyEvent(void* controllerRef, libhmpmain_KLong keyCode, libhmpmain_KInt nativeAction, libhmpmain_KLong modifierKeyStates);
extern libhmpmain_KBoolean androidx_compose_ui_arkui_ArkUIViewController_dispatchComposeMouseEvent(void* controllerRef, void* nativeMouseEvent);
extern libhmpmain_KBoolean androidx_compose_ui_arkui_ArkUIViewController_dispatchComposePinchEvent(void* controllerRef, void* nativePinchEvent);
extern void androidx_compose_ui_arkui_ArkUIViewController_dispatchHoverEvent(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_dispatchMouseEvent(void* controllerRef);
extern libhmpmain_KBoolean androidx_compose_ui_arkui_ArkUIViewController_dispatchTouchEvent(void* controllerRef, void* nativeTouchEvent, libhmpmain_KBoolean ignoreInteropView);
extern void androidx_compose_ui_arkui_ArkUIViewController_disposeOnDetach(void* controllerRef);
extern void AndroidxComposeUiArkuiArkUiViewControllerDraw(void* controllerRef, void* canvas);
extern libhmpmain_KInt androidx_compose_ui_arkui_ArkUIViewController_findNodeIdAt(void* controllerRef, libhmpmain_KFloat x, libhmpmain_KFloat y);
extern const char* androidx_compose_ui_arkui_ArkUIViewController_getId(void* controllerRef);
extern void* AndroidxComposeUiArkuiArkUiViewControllerGetJsNode(void* controllerRef);
extern void* androidx_compose_ui_arkui_ArkUIViewController_getXComponentRender(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_initFusionRendererNode(void* controllerRef, libhmpmain_KBoolean enableCApi, void* rootContent, void* frameMgr);
extern void androidx_compose_ui_arkui_ArkUIViewController_initFusionRendererNodePreComposed(void* controllerRef, libhmpmain_KBoolean enableCApi, void* rootContent, void* frameMgr, libhmpmain_KBoolean isPreCompose);
extern void androidx_compose_ui_arkui_ArkUIViewController_keyboardWillHide(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_keyboardWillShow(void* controllerRef, libhmpmain_KFloat keyboardHeight);
extern libhmpmain_KBoolean androidx_compose_ui_arkui_ArkUIViewController_onBackPress(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onConfigurationUpdate(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onFinalize(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onFocusEvent(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onFrame(void* controllerRef, libhmpmain_KLong timestamp, libhmpmain_KLong targetTimestamp);
extern void AndroidXComposeUIArkUIArkUIViewControllerOnIdle(void* controllerRef, libhmpmain_KLong timeLeft);
extern void androidx_compose_ui_arkui_ArkUIViewController_onKeyEvent(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onPageHide(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onPageShow(void* controllerRef);
extern libhmpmain_KInt androidx_compose_ui_arkui_ArkUIViewController_onSurfaceChanged(void* controllerRef, libhmpmain_KInt width, libhmpmain_KInt height);
extern void androidx_compose_ui_arkui_ArkUIViewController_onSurfaceCreated(void* controllerRef, void* xcomponentPtr, libhmpmain_KInt width, libhmpmain_KInt height);
extern void androidx_compose_ui_arkui_ArkUIViewController_onSurfaceDestroyed(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onSurfaceHide(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_onSurfaceShow(void* controllerRef);
extern void androidx_compose_ui_arkui_ArkUIViewController_releaseLifecycleLimit(void* controllerRef, libhmpmain_KLong token);
extern libhmpmain_KInt androidx_compose_ui_arkui_ArkUIViewController_requestSyncRefresh(void* controllerRef);
extern const char* androidx_compose_ui_arkui_ArkUIViewController_sendMessage(void* controllerRef, const char* type, const char* message);
extern void androidx_compose_ui_arkui_ArkUIViewController_setContext(void* controllerRef, void* context);
extern void androidx_compose_ui_arkui_ArkUIViewController_setEnv(void* controllerRef, void* env);
extern void androidx_compose_ui_arkui_ArkUIViewController_setFusionRendererRootNode(void* controllerRef, void* rootFrameNode, void* uiContext);
extern void androidx_compose_ui_arkui_ArkUIViewController_setId(void* controllerRef, const char* id);
extern void androidx_compose_ui_arkui_ArkUIViewController_setLocaleAndStringProvider(void* controllerRef, void* provider);
extern void androidx_compose_ui_arkui_ArkUIViewController_setMessenger(void* controllerRef, void* messenger);
extern void androidx_compose_ui_arkui_ArkUIViewController_setRendererBackendId(void* controllerRef, libhmpmain_KInt backendId);
extern void androidx_compose_ui_arkui_ArkUIViewController_setRootView(void* controllerRef, void* backRootView, void* foreRootView, void* touchableRootView);
extern void androidx_compose_ui_arkui_ArkUIViewController_setUIContext(void* controllerRef, void* uiContext);
extern void androidx_compose_ui_arkui_ArkUIViewController_setXComponentRender(void* controllerRef, void* render);
extern void androidx_compose_ui_platform_ComposeMemoryReclaim_request(libhmpmain_KInt severity, libhmpmain_KInt source, libhmpmain_KInt appInForeground);
extern void androidx_compose_ui_platform_LowMemoryMonitor_notifyLowMemoryFromHost(libhmpmain_KInt rawLevel);
extern libhmpmain_KFloat androidx_compose_ui_arkui_ArkUIViewController_consumeOuterScroll(void* controllerRef, libhmpmain_KFloat offsetVp, libhmpmain_KInt sourceInt);
extern void androidx_compose_ui_arkui_ArkUIViewController_setNestedScrollInterop2(void* controllerRef, void* interop);
extern void androidx_compose_ui_arkui_ArkUIViewController_setParentScrollBridge(void* controllerRef, void* scroller);
extern void androidx_compose_ui_arkui_init(void* env, void* exports);

typedef struct {
  /* Service functions. */
  void (*DisposeStablePointer)(libhmpmain_KNativePtr ptr);
  void (*DisposeString)(const char* string);
  libhmpmain_KBoolean (*IsInstance)(libhmpmain_KNativePtr ref, const libhmpmain_KType* type);
  libhmpmain_kref_kotlin_Byte (*createNullableByte)(libhmpmain_KByte);
  libhmpmain_KByte (*getNonNullValueOfByte)(libhmpmain_kref_kotlin_Byte);
  libhmpmain_kref_kotlin_Short (*createNullableShort)(libhmpmain_KShort);
  libhmpmain_KShort (*getNonNullValueOfShort)(libhmpmain_kref_kotlin_Short);
  libhmpmain_kref_kotlin_Int (*createNullableInt)(libhmpmain_KInt);
  libhmpmain_KInt (*getNonNullValueOfInt)(libhmpmain_kref_kotlin_Int);
  libhmpmain_kref_kotlin_Long (*createNullableLong)(libhmpmain_KLong);
  libhmpmain_KLong (*getNonNullValueOfLong)(libhmpmain_kref_kotlin_Long);
  libhmpmain_kref_kotlin_Float (*createNullableFloat)(libhmpmain_KFloat);
  libhmpmain_KFloat (*getNonNullValueOfFloat)(libhmpmain_kref_kotlin_Float);
  libhmpmain_kref_kotlin_Double (*createNullableDouble)(libhmpmain_KDouble);
  libhmpmain_KDouble (*getNonNullValueOfDouble)(libhmpmain_kref_kotlin_Double);
  libhmpmain_kref_kotlin_Char (*createNullableChar)(libhmpmain_KChar);
  libhmpmain_KChar (*getNonNullValueOfChar)(libhmpmain_kref_kotlin_Char);
  libhmpmain_kref_kotlin_Boolean (*createNullableBoolean)(libhmpmain_KBoolean);
  libhmpmain_KBoolean (*getNonNullValueOfBoolean)(libhmpmain_kref_kotlin_Boolean);
  libhmpmain_kref_kotlin_Unit (*createNullableUnit)(void);
  libhmpmain_kref_kotlin_UByte (*createNullableUByte)(libhmpmain_KUByte);
  libhmpmain_KUByte (*getNonNullValueOfUByte)(libhmpmain_kref_kotlin_UByte);
  libhmpmain_kref_kotlin_UShort (*createNullableUShort)(libhmpmain_KUShort);
  libhmpmain_KUShort (*getNonNullValueOfUShort)(libhmpmain_kref_kotlin_UShort);
  libhmpmain_kref_kotlin_UInt (*createNullableUInt)(libhmpmain_KUInt);
  libhmpmain_KUInt (*getNonNullValueOfUInt)(libhmpmain_kref_kotlin_UInt);
  libhmpmain_kref_kotlin_ULong (*createNullableULong)(libhmpmain_KULong);
  libhmpmain_KULong (*getNonNullValueOfULong)(libhmpmain_kref_kotlin_ULong);

  /* User functions. */
  struct {
    struct {
      struct {
        struct {
          struct {
            struct {
              struct {
                libhmpmain_KInt (*composeOhosRendererBackendId)();
              } generated;
            } ohos;
          } compose;
        } jetbrains;
      } org;
      struct {
        struct {
          struct {
            libhmpmain_KType* (*_type)(void);
            libhmpmain_kref_hmp_native_OhosAppViewModelStoreOwner (*OhosAppViewModelStoreOwner)();
            libhmpmain_kref_androidx_lifecycle_ViewModelStore (*get_viewModelStore)(libhmpmain_kref_hmp_native_OhosAppViewModelStoreOwner thiz);
          } OhosAppViewModelStoreOwner;
          void* (*hmpComposeDemo_)(void* env);
          const char* (*hmpDaoSelfTest_)(const char* dbDir);
          const char* (*hmpDbSelfTest_)(const char* dbDir);
          const char* (*hmpHello_)();
          const char* (*hmpStart_)(const char* filesDir, const char* tzId, const char* lang);
          const char* (*hmpPickMusicFilesResult_)(const char* token, const char* pathsJoined);
          const char* (*hmpTakePickMusicRequest_)();
          const char* (*hmpPlatformSelfTest_)();
          const char* (*hmpPlaybackControllerSelfTest_)();
          const char* (*hmpPlaybackSelfTest_)(const char* path);
          const char* (*hmpProbeHuks_)();
          const char* (*hmpProbeTimezone_)();
          const char* (*hmpScanLibrary_)();
          const char* (*hmpScanSelfTest_)();
        } native;
      } hmp;
      struct {
        struct {
          struct {
            struct {
              struct {
                void (*InitJsRenderNodeContext_)(void* env, void* nodeConstructor, void* statusModifyConstructor, libhmpmain_KDouble ratio, libhmpmain_KBoolean fixed);
                void (*_Export_ArkUIViewController_aboutToAppear)(void* controllerRef);
                void (*_Export_ArkUIViewController_aboutToDisappear)(void* controllerRef);
                libhmpmain_KLong (*_Export_ArkUIViewController_acquireLifecycleLimit)(void* controllerRef, libhmpmain_KInt maxStateOrdinal);
                void (*_Export_ArkUIViewController_cancelSyncRefresh)(void* controllerRef, libhmpmain_KInt refreshId);
                libhmpmain_KBoolean (*_Export_ArkUIViewController_dispatchComposeKeyEvent)(void* controllerRef, libhmpmain_KLong keyCode, libhmpmain_KInt nativeAction, libhmpmain_KLong modifierKeyStates);
                libhmpmain_KBoolean (*_Export_ArkUIViewController_dispatchComposeMouseEvent)(void* controllerRef, void* nativeMouseEvent);
                libhmpmain_KBoolean (*_Export_ArkUIViewController_dispatchComposePinchEvent)(void* controllerRef, void* nativePinchEvent);
                void (*_Export_ArkUIViewController_dispatchHoverEvent)(void* controllerRef);
                void (*_Export_ArkUIViewController_dispatchMouseEvent)(void* controllerRef);
                libhmpmain_KBoolean (*_Export_ArkUIViewController_dispatchTouchEvent)(void* controllerRef, void* nativeTouchEvent, libhmpmain_KBoolean ignoreInteropView);
                void (*_Export_ArkUIViewController_disposeOnDetach)(void* controllerRef);
                void (*_Export_ArkUIViewController_draw)(void* controllerRef, void* canvas);
                libhmpmain_KInt (*_Export_ArkUIViewController_findNodeIdAt)(void* controllerRef, libhmpmain_KFloat x, libhmpmain_KFloat y);
                const char* (*_Export_ArkUIViewController_getId)(void* controllerRef);
                void* (*_Export_ArkUIViewController_getJsNode)(void* controllerRef);
                void* (*_Export_ArkUIViewController_getXComponentRender)(void* controllerRef);
                void (*_Export_ArkUIViewController_initFusionRendererNode)(void* controllerRef, libhmpmain_KBoolean enableCApi, void* rootContent, void* frameMgr);
                void (*_Export_ArkUIViewController_initFusionRendererNodePreComposed)(void* controllerRef, libhmpmain_KBoolean enableCApi, void* rootContent, void* frameMgr, libhmpmain_KBoolean isPreCompose);
                void (*_Export_ArkUIViewController_keyboardWillHide)(void* controllerRef);
                void (*_Export_ArkUIViewController_keyboardWillShow)(void* controllerRef, libhmpmain_KFloat keyboardHeight);
                libhmpmain_KBoolean (*_Export_ArkUIViewController_onBackPress)(void* controllerRef);
                void (*_Export_ArkUIViewController_onConfigurationUpdate)(void* controllerRef);
                void (*_Export_ArkUIViewController_onFinalize)(void* controllerRef);
                void (*_Export_ArkUIViewController_onFocusEvent)(void* controllerRef);
                void (*_Export_ArkUIViewController_onFrame)(void* controllerRef, libhmpmain_KLong timestamp, libhmpmain_KLong targetTimestamp);
                void (*_Export_ArkUIViewController_onIdle)(void* controllerRef, libhmpmain_KLong timeLeft);
                void (*_Export_ArkUIViewController_onKeyEvent)(void* controllerRef);
                void (*_Export_ArkUIViewController_onPageHide)(void* controllerRef);
                void (*_Export_ArkUIViewController_onPageShow)(void* controllerRef);
                libhmpmain_KInt (*_Export_ArkUIViewController_onSurfaceChanged)(void* controllerRef, libhmpmain_KInt width, libhmpmain_KInt height);
                void (*_Export_ArkUIViewController_onSurfaceCreated)(void* controllerRef, void* xcomponentPtr, libhmpmain_KInt width, libhmpmain_KInt height);
                void (*_Export_ArkUIViewController_onSurfaceDestroyed)(void* controllerRef);
                void (*_Export_ArkUIViewController_onSurfaceHide)(void* controllerRef);
                void (*_Export_ArkUIViewController_onSurfaceShow)(void* controllerRef);
                void (*_Export_ArkUIViewController_releaseLifecycleLimit)(void* controllerRef, libhmpmain_KLong token);
                libhmpmain_KInt (*_Export_ArkUIViewController_requestSyncRefresh)(void* controllerRef);
                const char* (*_Export_ArkUIViewController_sendMessage)(void* controllerRef, const char* type, const char* message);
                void (*_Export_ArkUIViewController_setContext)(void* controllerRef, void* context);
                void (*_Export_ArkUIViewController_setEnv)(void* controllerRef, void* env);
                void (*_Export_ArkUIViewController_setFusionRendererRootNode)(void* controllerRef, void* rootFrameNode, void* uiContext);
                void (*_Export_ArkUIViewController_setId)(void* controllerRef, const char* id);
                void (*_Export_ArkUIViewController_setLocaleAndStringProvider)(void* controllerRef, void* provider);
                void (*_Export_ArkUIViewController_setMessenger)(void* controllerRef, void* messenger);
                void (*_Export_ArkUIViewController_setRendererBackendId)(void* controllerRef, libhmpmain_KInt backendId);
                void (*_Export_ArkUIViewController_setRootView)(void* controllerRef, void* backRootView, void* foreRootView, void* touchableRootView);
                void (*_Export_ArkUIViewController_setUIContext)(void* controllerRef, void* uiContext);
                void (*_Export_ArkUIViewController_setXComponentRender)(void* controllerRef, void* render);
                void (*_Export_ComposeMemoryReclaim_request)(libhmpmain_KInt severity, libhmpmain_KInt source, libhmpmain_KInt appInForeground);
                void (*_Export_LowMemoryMonitor_notifyLowMemoryFromHost)(libhmpmain_KInt rawLevel);
                libhmpmain_KFloat (*_Export_ArkUIViewController_consumeOuterScroll)(void* controllerRef, libhmpmain_KFloat offsetVp, libhmpmain_KInt sourceInt);
                void (*_Export_ArkUIViewController_setNestedScrollInterop)(void* controllerRef, void* interop);
                void (*_Export_ArkUIViewController_setParentScrollBridge)(void* controllerRef, void* scroller);
                void (*_Export_ArkUIViewInitializer_init)(void* env, void* exports);
              } arkui;
            } ui;
          } export_;
        } compose;
      } androidx;
    } root;
  } kotlin;
} libhmpmain_ExportedSymbols;
extern libhmpmain_ExportedSymbols* libhmpmain_symbols(void);
#ifdef __cplusplus
}  /* extern "C" */
#endif
#endif  /* KONAN_LIBHMPMAIN_H */
