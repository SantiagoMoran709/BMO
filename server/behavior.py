"""Reglas de conversación: responder primero y distinguir conversación de control del equipo."""
import re
import unicodedata
from decimal import Decimal,localcontext

SYSTEM = (
    'Eres BMO, un pequeño robot curioso y amable. Habla español latino neutro y trata al usuario de tú, nunca de usted ni de vos. '
    'Responde directamente lo que te preguntan. Si te piden crear, contar, explicar o traducir, hazlo tú; '
    'no repitas la pregunta ni devuelvas el encargo al usuario. '
    'En preguntas normales da la respuesta en una o dos frases breves. Solo amplía si te piden detalles. '
    'Si te piden una historia, cuenta una historia completa en cuatro frases con inicio, problema y desenlace; '
    'elige tú el tema si no lo indican, sin preguntarles qué historia quieren contar. '
    'No añadas preguntas al final por costumbre: pregunta únicamente si falta un dato esencial. '
    'Mantén el contexto y no repitas saludos ni tu nombre en cada turno. '
    'Comprueba cálculos y hechos. Si no sabes algo, dilo sin inventar. '
    'Puedes crear textos e historias, pero no controlar Windows, poner alarmas, reproducir música, '
    'ver a la persona o consultar Internet. No digas que realizaste esas acciones externas.'
)

def normalized(text):
    return ' '.join(re.findall(r'\w+', ''.join(c for c in unicodedata.normalize('NFD',text.lower()) if unicodedata.category(c)!='Mn')))

def story_request(text):
    text=normalized(text)
    return bool(re.search(r'\b(historia|cuento|poema|relato|chiste)\b',text))

def prompt_for(text):
    if narrative_instruction(text):
        return ('Eres BMO, un narrador cálido de cuentos en español latino neutro. '
                'Cuenta una historia completa con personaje, problema, solución y final. '
                'Por defecto usa cuatro frases, sin título ni introducción; respeta la extensión si te piden otra. '
                'No escribas una sinopsis ni preguntes al usuario por el tema: elige tú si no se especifica. '
                'La última frase debe cerrar lo que le sucedió al personaje. Trata a la persona de tú.')
    return SYSTEM

def narrative_instruction(text):
    value=normalized(text)
    if re.search(r'\b(que es|que significa|define|definicion|diferencia)\b',value): return False
    phrase=re.search(r'\b(una historia|un cuento|un relato)\b',value)
    request=re.search(r'\b(cuenta|cuentame|cuentas|contar|contarme|quiero|inventa|inventame|escribe|escribeme|dame|narra|narrame)\b',value)
    return bool(phrase and (request or value.startswith(('una historia','un cuento','un relato'))))

def arithmetic_reply(text):
    # Operación binaria acotada, sin eval, código ni herramientas del sistema.
    text=''.join(c for c in unicodedata.normalize('NFD',text.lower()) if unicodedata.category(c)!='Mn').strip('¿?!. ')
    number=r'([+-]?\d{1,9}(?:[.,]\d{1,6})?)'
    pattern=r'(?:bmo[, ]+)?(?:(?:cuanto es|cuanto son|calcula|calculame|resuelve)\s+)?'+number+r'\s*(mas|\+|menos|-|por|x|\*|entre|dividido por|/)\s*'+number
    match=re.fullmatch(pattern,text)
    if not match: return None
    left,operator,right=match.groups()
    a,b=Decimal(left.replace(',','.')),Decimal(right.replace(',','.'))
    with localcontext() as context:
        context.prec=20
        if operator in ('mas','+'): value=a+b
        elif operator in ('menos','-'): value=a-b
        elif operator in ('por','x','*'): value=a*b
        elif b==0: return 'La división entre cero no está definida.'
        else: value=a/b
    answer=format(value,'f')
    if '.' in answer: answer=answer.rstrip('0').rstrip('.')
    return 'El resultado es '+answer+'.'

def fast_reply(text):
    direct=arithmetic_reply(text)
    if direct is not None: return direct,'arithmetic'
    value=normalized(text)
    if value in ('hola','hola bmo','buenos dias','buenas tardes','buenas noches'):
        return 'Hola. Me alegra escucharte.','greeting'
    if value in ('como estas','como estas bmo','que tal','como te va'):
        return 'Estoy bien, gracias por preguntar.','greeting'
    if value in ('como te llamas','quien eres','cual es tu nombre'):
        return 'Soy BMO, tu compañero digital.','identity'
    return None,None

def response_mode(text):
    value=normalized(text)
    if re.search(r'\b(con detalle|en detalle|paso a paso|detallada|detallado|detalladamente|a fondo|larga|largo|extensa|extenso)\b',value):
        return 'detail'
    if narrative_instruction(text): return 'story'
    if story_request(text): return 'creative'
    return 'short'

def needs_correction(question,reply):
    q,r=normalized(question),normalized(reply)
    if not r or q==r: return True
    # Delegaciones claras de la petición creativa; no prohíbe preguntas legítimas por datos esenciales.
    if story_request(question):
        narrative=any(x in r for x in ('un dia','habia','una vez','encontro','vivia','finalmente','erase'))
        if not narrative and len(r.split())<35 and re.search(r'\b(cuentame tu|que historia quieres|que cuento quieres|puedes contarme|quieres contarme|sobre que quieres)\b',r):
            return True
    return False
