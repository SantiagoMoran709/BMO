"""Prueba real aislada con pesos base MIT: NO es un modelo de BMO ni una evaluación de parecido."""
import io
import json
import os
from pathlib import Path
import sys
import time
import uuid
import subprocess
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from voice_lab.common import DATA,HOME,RUNTIME,PYTHON,initialize,environment,read_json,write_json

def main():
    if 'BMO_RVC_LAB_DATA' not in os.environ: raise RuntimeError('La prueba requiere un directorio de datos aislado.')
    initialize()
    import torch,numpy as np,faiss,soundfile as sf
    torch.set_num_threads(2)
    base=RUNTIME/'rvc/models/pretraineds/hifi-gan/f0G32k.pth'
    checkpoint=torch.load(base,map_location='cpu',weights_only=True)
    weights=checkpoint['model']
    weights={k:v for k,v in weights.items() if 'enc_q' not in k}
    c=read_json(RUNTIME/'rvc/configs/32000.json'); m=c['model']; d=c['data']
    config=[d['filter_length']//2+1,32,m['inter_channels'],m['hidden_channels'],m['filter_channels'],m['n_heads'],
            m['n_layers'],m['kernel_size'],m['p_dropout'],m['resblock'],m['resblock_kernel_sizes'],m['resblock_dilation_sizes'],
            m['upsample_rates'],m['upsample_initial_channel'],m['upsample_kernel_sizes'],weights['emb_g.weight'].shape[0],m['gin_channels'],32000]
    pth=DATA/'fixture.pth'; ix=DATA/'fixture.index'
    torch.save(dict(weight=weights,config=config,version='v2',f0=1,vocoder='HiFi-GAN'),pth)
    index=faiss.IndexFlatL2(768); index.add(np.random.default_rng(42).normal(size=(32,768)).astype('float32'))
    faiss.write_index(index,str(ix))
    records=[]
    def run(job):
        folder=DATA/'jobs'/uuid.uuid4().hex; folder.mkdir()
        write_json(folder/'request.json',job)
        process=subprocess.run([str(PYTHON),str(Path(__file__).with_name('worker.py')),str(folder/'request.json')],
                               env=environment(job.get('device','cpu')),capture_output=True,timeout=600)
        (folder/'worker.log').write_bytes(process.stdout+process.stderr)
        result=read_json(folder/'result.json')
        records.append(dict(operation=job['operation'],**result))
        print(json.dumps(records[-1],ensure_ascii=True),flush=True)
        if not result['ok']: raise RuntimeError(str(folder/'worker.log'))
        return result['result']
    run(dict(operation='hardware',device='cuda'))
    model_id=uuid.uuid4().hex
    run(dict(operation='import_model',model_id=model_id,pth=str(pth),index=str(ix),name='FIXTURE BASE MIT: no BMO',provenance='Pesos base oficiales Applio MIT; prueba técnica sin identidad de personaje.'))
    # Origen sintético fijo ya generado por Android; no entrenamos ni usamos grabaciones del personaje.
    source=Path(os.environ['LOCALAPPDATA'])/'BMO/private/voice/voz-base-android.wav'
    y,sr=sf.read(source); y=y[:sr*3]
    audio_id=uuid.uuid4().hex; sf.write(DATA/'audio'/f'{audio_id}.wav',y,sr)
    result=run(dict(operation='infer',model_id=model_id,audio_id=audio_id,index_rate=.3,device='cpu',outputs=[uuid.uuid4().hex,uuid.uuid4().hex]))
    # El índice fixture solo prueba la ruta FAISS, no tiene significado acústico.
    assert all(x['seconds']>0 for x in result['runs'])
    if '--gpu' in sys.argv:
        run(dict(operation='infer',model_id=model_id,audio_id=audio_id,index_rate=.3,device='cuda',outputs=[uuid.uuid4().hex,uuid.uuid4().hex]))
    write_json(Path(__file__).resolve().parents[1]/'qa/rvc-smoke.json',dict(
        disclaimer='Prueba técnica con pesos base e índice artificial. NO mide calidad de BMO ni valida entrenamiento.',records=records))

if __name__=='__main__': main()
