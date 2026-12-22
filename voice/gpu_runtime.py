"""T3 en FP16 con autocast acotado; decodificador acústico en FP32."""
def enable_gpu(model, steps=20, acoustic_on_gpu=True):
    import torch
    if not torch.cuda.is_available():
        raise RuntimeError('CUDA no está disponible en este entorno.')
    # Move/convert modules in stages to avoid holding two full GPU copies.
    model.t3.to('cuda').half()
    torch.cuda.empty_cache()
    model.conds.t3=model.conds.t3.to(device='cuda')
    model.device='cuda'
    original_t3=model.t3.inference
    def t3_inference(*args,**kwargs):
        with torch.autocast('cuda',dtype=torch.float16):
            return original_t3(*args,**kwargs)
    model.t3.inference=t3_inference
    if acoustic_on_gpu:
        model.s3gen.to('cuda')
        for key,value in model.conds.gen.items():
            if torch.is_tensor(value): model.conds.gen[key]=value.to('cuda')
    else:
        original_s3=model.s3gen.inference
        def s3_inference(*args,**kwargs):
            kwargs['speech_tokens']=kwargs['speech_tokens'].cpu()
            return original_s3(*args,**kwargs)
        model.s3gen.inference=s3_inference
    original_flow=model.s3gen.flow.decoder.forward
    def high_quality_flow(*args,**kwargs):
        kwargs['n_timesteps']=steps
        return original_flow(*args,**kwargs)
    model.s3gen.flow.decoder.forward=high_quality_flow
    torch.cuda.empty_cache()
    return model
