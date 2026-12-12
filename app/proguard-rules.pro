# Keep CharacterView.lookPhase property accessed via ObjectAnimator.ofFloat(..., "lookPhase", ...)
-keepclassmembers class com.taigashinohara.youryounokotae.CharacterView {
    public float getLookPhase();
    public void setLookPhase(float);
}
