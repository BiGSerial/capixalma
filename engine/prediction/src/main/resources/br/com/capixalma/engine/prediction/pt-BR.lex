# Léxico de comunicação do Capixalma (pt-BR).
# Origem: escrito à mão pelos mantenedores do projeto Capixalma; não deriva de corpus,
# dicionário ou lista de frequência de terceiros. Pesos (1–9) são julgamento editorial
# de utilidade em comunicação aumentativa, não frequências medidas.
# Licença: GPL-3.0-or-later (a mesma do projeto).
#
# Formato (ADR 0008): TIPO|texto|atributos|peso
#   atributos separados por ';' : g=m|f  n=s|p  p=1s,3s,1p,3p  comp=INF,NP,DE,ADJ,COM,LOC,DIR,PARA,QUE,END
#   pl=plural  f=feminino  fpl=feminino plural  pres/impf/perf/cond=1s,3s,1p,3p (irregulares)
#   as=categoria (EXPR)  prep=preposição (CONTR)  art=artigo (CONTR)  start=peso no início de frase
#   tag=marcadores (obj, loc, dir = direção, int = intensificador, q = pergunta, cond = condicional frequente)
#   cls=classes de sentido do substantivo  sem=classes que o verbo/substantivo prefere a seguir
@format=1
@version=2026.12.0
@locale=pt-BR
@license=GPL-3.0-or-later

# ---- Pronomes pessoais -------------------------------------------------------------
PRON|eu|p=1s;start=9|9
PRON|você|p=3s;start=8.6;tag=obj,q|9
PRON|nós|p=1p;start=7.6;tag=obj|7
PRON|ele|p=3s;g=m;start=5;tag=obj|7
PRON|ela|p=3s;g=f;start=5;tag=obj|7
PRON|vocês|p=3p;start=4;tag=obj,q|6
PRON|eles|p=3p;g=m;start=3;tag=obj|6
PRON|elas|p=3p;g=f;start=3;tag=obj|5
EXPR|a gente|as=PRON;p=3s;start=4|6
OBJ|mim||7
OBJ|comigo||6
OBJ|tudo||6
OBJ|nada||6
OBJ|alguém|start=2|6
OBJ|ninguém||5
OBJ|isso|start=3|7
OBJ|isto||4
OBJ|aquilo||4
OBJ|todo mundo||4
CLITIC|me|start=4|8
CLITIC|te||6
CLITIC|lhe||3
CLITIC|se||3
NEG|não|start=8.4|9
NEG|nunca||5

# ---- Perguntas, interjeições, conjunções ---------------------------------------------
QW|onde|start=6.4|8
QW|que|start=5.6|8
QW|como|start=5.8|8
QW|quando|start=5|7
QW|quem|start=4.6|7
QW|qual|start=4.4|7
QW|quanto|start=3|5
EXPR|o que|as=QW;start=5.4|8
EXPR|por que|as=QW;start=4.4|7
INTJ|oi|start=6.2|8
INTJ|olá|start=3|5
INTJ|sim|start=5|8
INTJ|tchau|start=3|5
INTJ|obrigado|g=m;start=6|8
INTJ|obrigada|g=f;start=6|8
INTJ|desculpa|start=4|6
INTJ|ai|start=3|5
INTJ|calma|start=2|4
INTJ|socorro|start=3|5
EXPR|bom dia|as=INTJ;start=6.6|8
EXPR|boa tarde|as=INTJ;start=5.2|7
EXPR|boa noite|as=INTJ;start=5.2|7
EXPR|tudo bem|as=INTJ;start=6.1|8
EXPR|muito obrigado|as=INTJ;g=m;start=4|6
EXPR|muito obrigada|as=INTJ;g=f;start=4|6
EXPR|com licença|as=INTJ;start=3|5
EXPR|me desculpe|as=INTJ;start=3|5
CONJ|e||8
CONJ|mas||7
CONJ|porque||7
CONJ|que||6
CONJ|ou||5
CONJ|se||5
CONJ|então|start=2|5

# ---- Advérbios ------------------------------------------------------------------------
ADV|agora|start=3|8
ADV|hoje|start=3|7
ADV|amanhã|start=2|6
ADV|ontem|start=2|5
ADV|depois|start=2|6
ADV|antes||4
ADV|aqui|tag=loc,dir|7
ADV|ali|tag=loc,dir|4
ADV|lá|tag=loc,dir|6
ADV|bem||8
ADV|mal||6
ADV|muito|tag=int|8
ADV|pouco|tag=int|5
ADV|mais|tag=int|7
ADV|menos|tag=int|5
ADV|também||7
ADV|já||6
ADV|ainda||5
ADV|sempre||5
ADV|logo||4
ADV|cedo||4
ADV|tarde||5
ADV|devagar||5
ADV|rápido||5
ADV|melhor||6
ADV|pior||4
ADV|demais||5
ADV|só||5
ADV|talvez|start=2|5
ADV|junto||4
EXPR|por favor|as=ADV;start=4|9
EXPR|de novo|as=ADV|6
EXPR|mais tarde|as=ADV|6
EXPR|um pouco|as=ADV|6
EXPR|daqui a pouco|as=ADV|5
EXPR|agora não|as=ADV|4
EXPR|em casa|as=LOC|7
EXPR|para casa|as=LOC;tag=dir|6
EXPR|ao banheiro|as=LOC;tag=dir|7
EXPR|na cama|as=LOC|6
EXPR|lá fora|as=LOC|5

# ---- Determinantes ----------------------------------------------------------------------
ART|o|g=m;n=s|8
ART|a|g=f;n=s|8
ART|os|g=m;n=p|6
ART|as|g=f;n=p|6
ART|um|g=m;n=s|8
ART|uma|g=f;n=s|8
ART|uns|g=m;n=p|3
ART|umas|g=f;n=p|3
POSS|meu|g=m;n=s;start=3|7
POSS|minha|g=f;n=s;start=3.4|7
POSS|meus|g=m;n=p;start=1|5
POSS|minhas|g=f;n=p;start=1|5
POSS|seu|g=m;n=s|5
POSS|sua|g=f;n=s|5
POSS|seus|g=m;n=p|3
POSS|suas|g=f;n=p|3
POSS|nosso|g=m;n=s|4
POSS|nossa|g=f;n=s|4
DEM|este|g=m;n=s|3
DEM|esta|g=f;n=s|3
DEM|esse|g=m;n=s|5
DEM|essa|g=f;n=s|5
DEM|aquele|g=m;n=s|3
DEM|aquela|g=f;n=s|3
DEM|outro|g=m;n=s|5
DEM|outra|g=f;n=s|5
DEM|mais um|g=m;n=s|4
DEM|mais uma|g=f;n=s|4
NUM|dois|g=m;n=p|4
NUM|duas|g=f;n=p|4
NUM|três|n=p|3

# ---- Preposições e contrações -----------------------------------------------------------
PREP|de||8
PREP|em||7
PREP|com||8
PREP|para||8
PREP|pra||5
PREP|por||5
PREP|a||4
PREP|sem||5
PREP|até||4
PREP|sobre||3
CONTR|do|prep=de;art=o;g=m;n=s|7
CONTR|da|prep=de;art=a;g=f;n=s|7
CONTR|dos|prep=de;art=os;g=m;n=p|5
CONTR|das|prep=de;art=as;g=f;n=p|5
CONTR|no|prep=em;art=o;g=m;n=s|7
CONTR|na|prep=em;art=a;g=f;n=s|7
CONTR|nos|prep=em;art=os;g=m;n=p|4
CONTR|nas|prep=em;art=as;g=f;n=p|5
CONTR|num|prep=em;art=um;g=m;n=s|3
CONTR|numa|prep=em;art=uma;g=f;n=s|3
CONTR|ao|prep=a;art=o;g=m;n=s|6
CONTR|à|prep=a;art=a;g=f;n=s|5
CONTR|aos|prep=a;art=os;g=m;n=p|3
CONTR|às|prep=a;art=as;g=f;n=p|4
CONTR|pelo|prep=por;art=o;g=m;n=s|4
CONTR|pela|prep=por;art=a;g=f;n=s|4
CONTR|pelos|prep=por;art=os;g=m;n=p|3
CONTR|pelas|prep=por;art=as;g=f;n=p|3
CONTR|dele|prep=de;tag=pron|5
CONTR|dela|prep=de;tag=pron|5
CONTR|deles|prep=de;tag=pron|3
CONTR|delas|prep=de;tag=pron|3
CONTR|nele|prep=em;tag=pron|3
CONTR|nela|prep=em;tag=pron|3

# ---- Verbos (infinitivo; formas geradas por regras, irregulares explícitas) ----------
VERB|querer|comp=INF,NP;pres=quero,quer,queremos,querem;perf=quis,quis,quisemos,quiseram;start=8.2;sem=drink,food,thing,med,media|9
VERB|precisar|comp=INF,DE,NP;start=8;sem=med,thing,person,drink,food|9
VERB|estar|comp=ADJ,COM,LOC,END;pres=estou,está,estamos,estão;perf=estive,esteve,estivemos,estiveram;start=7.8;sem=feel,place|9
VERB|ir|comp=INF,DIR,PARA;pres=vou,vai,vamos,vão;perf=fui,foi,fomos,foram;impf=ia,ia,íamos,iam;start=6;sem=place|9
VERB|poder|comp=INF;pres=posso,pode,podemos,podem;perf=pude,pôde,pudemos,puderam;start=6.2;tag=cond,q|9
VERB|gostar|comp=DE;tag=cond;start=5;sem=food,drink,media,person|8
VERB|ter|comp=NP;pres=tenho,tem,temos,têm;perf=tive,teve,tivemos,tiveram;impf=tinha,tinha,tínhamos,tinham;start=5.6;sem=feel,thing,person|8
VERB|ser|comp=ADJ,NP;pres=sou,é,somos,são;perf=fui,foi,fomos,foram;impf=era,era,éramos,eram|8
VERB|sentir|comp=NP,ADJ;pres=sinto,sente,sentimos,sentem;start=4;sem=feel|7
VERB|fazer|comp=NP;pres=faço,faz,fazemos,fazem;perf=fiz,fez,fizemos,fizeram;cond=faria,faria,faríamos,fariam|8
VERB|dizer|comp=NP,QUE;pres=digo,diz,dizemos,dizem;perf=disse,disse,dissemos,disseram;cond=diria,diria,diríamos,diriam|6
VERB|saber|comp=NP,INF,QUE;pres=sei,sabe,sabemos,sabem;perf=soube,soube,soubemos,souberam;start=3|7
VERB|ver|comp=NP;pres=vejo,vê,vemos,veem;perf=vi,viu,vimos,viram;impf=via,via,víamos,viam;sem=media,person|7
VERB|vir|comp=DIR,PARA,END;pres=venho,vem,vimos,vêm;perf=vim,veio,viemos,vieram;impf=vinha,vinha,vínhamos,vinham|6
VERB|dar|comp=NP;pres=dou,dá,damos,dão;perf=dei,deu,demos,deram;sem=drink,food,med,thing|6
VERB|trazer|comp=NP;pres=trago,traz,trazemos,trazem;perf=trouxe,trouxe,trouxemos,trouxeram;cond=traria,traria,traríamos,trariam;sem=drink,food,med,thing|6
VERB|dormir|comp=END;pres=durmo,dorme,dormimos,dormem|7
VERB|ouvir|comp=NP;pres=ouço,ouve,ouvimos,ouvem;sem=media|6
VERB|pedir|comp=NP;pres=peço,pede,pedimos,pedem|5
VERB|sair|comp=END,LOC,DE;pres=saio,sai,saímos,saem;perf=saí,saiu,saímos,saíram;impf=saía,saía,saíamos,saíam;sem=place|7
VERB|falar|comp=NP,COM,END;sem=person|8
VERB|comer|comp=NP,END;sem=food|8
VERB|beber|comp=NP;sem=drink|8
VERB|tomar|comp=NP;sem=drink,med,food|7
VERB|ajudar|comp=NP,END|8
VERB|chamar|comp=NP;sem=person|7
VERB|ligar|comp=PARA,NP;perf=liguei,ligou,ligamos,ligaram;sem=device,person|6
VERB|esperar|comp=NP,END;sem=person|7
VERB|descansar|comp=END|7
VERB|voltar|comp=DIR,PARA,END;sem=place|6
VERB|deitar|comp=END|6
VERB|sentar|comp=END|6
VERB|levantar|comp=END|6
VERB|andar|comp=END|5
VERB|passear|comp=END;pres=passeio,passeia,passeamos,passeiam|5
VERB|assistir|comp=NP;sem=media|6
VERB|ler|comp=NP;pres=leio,lê,lemos,leem;perf=li,leu,lemos,leram|5
VERB|escrever|comp=NP|5
VERB|brincar|comp=END,COM;perf=brinquei,brincou,brincamos,brincaram|4
VERB|jogar|comp=NP;perf=joguei,jogou,jogamos,jogaram|4
VERB|conversar|comp=COM,END|6
VERB|entender|comp=NP,END|6
VERB|lembrar|comp=DE,END|5
VERB|esquecer|comp=NP;pres=esqueço,esquece,esquecemos,esquecem|4
VERB|cuidar|comp=DE|4
VERB|trocar|comp=NP;perf=troquei,trocou,trocamos,trocaram;sem=thing|6
VERB|abrir|comp=NP;sem=open,device|6
VERB|fechar|comp=NP;sem=open|6
VERB|desligar|comp=NP;perf=desliguei,desligou,desligamos,desligaram;sem=device|5
VERB|apagar|comp=NP;perf=apaguei,apagou,apagamos,apagaram;sem=device|4
VERB|acender|comp=NP;sem=device|4
VERB|limpar|comp=NP;sem=body,thing,place|5
VERB|lavar|comp=NP;sem=body,thing|5
VERB|escovar|comp=NP;sem=body|4
VERB|vestir|comp=NP;pres=visto,veste,vestimos,vestem|4
VERB|tirar|comp=NP;sem=thing|5
VERB|colocar|comp=NP;perf=coloquei,colocou,colocamos,colocaram;sem=thing|5
VERB|pegar|comp=NP;perf=peguei,pegou,pegamos,pegaram;sem=thing,drink,med|6
VERB|mudar|comp=NP,DE;sem=thing|5
VERB|comprar|comp=NP|5
VERB|visitar|comp=NP;sem=person,place|4
VERB|encontrar|comp=NP|4
VERB|conhecer|comp=NP;pres=conheço,conhece,conhecemos,conhecem|4
VERB|amar|comp=NP;sem=person|6
VERB|adorar|comp=NP|5
VERB|achar|comp=NP,QUE|6
VERB|pensar|comp=END,QUE|5
VERB|morar|comp=LOC|4
VERB|trabalhar|comp=END|4
VERB|viajar|comp=END,PARA|4
VERB|chegar|comp=LOC,DIR,END;perf=cheguei,chegou,chegamos,chegaram|5
VERB|ficar|comp=ADJ,LOC,END;perf=fiquei,ficou,ficamos,ficaram;sem=place|7
VERB|parar|comp=END,DE|5
VERB|começar|comp=END;pres=começo,começa,começamos,começam;perf=comecei,começou,começamos,começaram|4
VERB|tentar|comp=INF|4
VERB|mostrar|comp=NP|5
VERB|explicar|comp=NP;perf=expliquei,explicou,explicamos,explicaram|4
VERB|perguntar|comp=NP,END|4
VERB|responder|comp=NP,END|4
VERB|repetir|comp=NP,END;pres=repito,repete,repetimos,repetem|6
VERB|agradecer|comp=NP;pres=agradeço,agradece,agradecemos,agradecem|4
VERB|chorar|comp=END|4
VERB|rir|comp=END;pres=rio,ri,rimos,riem|3
VERB|respirar|comp=END|4
VERB|tossir|comp=END;pres=tusso,tosse,tossimos,tossem|3
VERB|doer|comp=END;pres=doo,dói,doemos,doem;perf=doí,doeu,doemos,doeram|5
VERB|acordar|comp=END|5
VERB|virar|comp=NP,END|4
VERB|mexer|comp=NP,END|4
VERB|segurar|comp=NP|4
VERB|deixar|comp=INF,NP|5
VERB|receber|comp=NP|4
VERB|mandar|comp=NP|4
VERB|estudar|comp=END|3
VERB|cantar|comp=NP,END|3
VERB|tocar|comp=NP;perf=toquei,tocou,tocamos,tocaram|3
VERB|desculpar|comp=NP|3
VERB|conseguir|comp=INF,END;pres=consigo,consegue,conseguimos,conseguem|6
VERB|acontecer|comp=END;pres=aconteço,acontece,acontecemos,acontecem|4
EXPR|gostaria de|as=VERB;p=1s,3s;start=7|9
EXPR|gostaríamos de|as=VERB;p=1p|6
EXPR|me ajudar|as=INF|8
EXPR|me ajuda|as=VERB;p=3s|5
EXPR|tomar banho|as=INF|7
EXPR|ir ao banheiro|as=INF|7
EXPR|fazer xixi|as=INF|5
EXPR|assistir televisão|as=INF|5
EXPR|mudar de posição|as=INF|5
EXPR|ficar sozinho|as=INF|4
EXPR|falar com você|as=INF|5

# ---- Substantivos --------------------------------------------------------------------
NOUN|água|g=f;cls=drink|9
NOUN|comida|g=f;cls=food|8
NOUN|café|g=m;cls=drink|7
NOUN|leite|g=m;cls=drink|6
NOUN|suco|g=m;cls=drink|6
NOUN|chá|g=m;cls=drink|5
NOUN|pão|g=m;pl=pães;cls=food|6
NOUN|fruta|g=f;cls=food|5
NOUN|banana|g=f;cls=food|4
NOUN|maçã|g=f;cls=food|4
NOUN|arroz|g=m;pl=arrozes;cls=food|4
NOUN|feijão|g=m;pl=feijões;cls=food|4
NOUN|carne|g=f;cls=food|4
NOUN|frango|g=m;cls=food|4
NOUN|sopa|g=f;cls=food|5
NOUN|bolo|g=m;cls=food|4
NOUN|biscoito|g=m;cls=food|4
NOUN|sorvete|g=m;cls=food|4
NOUN|chocolate|g=m;cls=food|4
NOUN|remédio|g=m;cls=med|8
NOUN|comprimido|g=m;cls=med|4
NOUN|copo|g=m;cls=thing|6
NOUN|prato|g=m;cls=thing|4
NOUN|colher|g=f;pl=colheres;cls=thing|4
NOUN|garrafa|g=f;cls=thing|4
NOUN|xícara|g=f;cls=thing|3
NOUN|canudo|g=m;cls=thing|4
NOUN|cabeça|g=f;cls=body|7
NOUN|barriga|g=f;cls=body|6
NOUN|estômago|g=m;cls=body|5
NOUN|perna|g=f;cls=body|6
NOUN|braço|g=m;cls=body|5
NOUN|pé|g=m;cls=body|5
NOUN|mão|g=f;pl=mãos;cls=body|5
NOUN|costas|g=f;n=p;cls=body|6
NOUN|garganta|g=f;cls=body|6
NOUN|dente|g=m;cls=body|4
NOUN|olho|g=m;cls=body|4
NOUN|ouvido|g=m;cls=body|4
NOUN|peito|g=m;cls=body|5
NOUN|coração|g=m;pl=corações;cls=body|4
NOUN|joelho|g=m;cls=body|4
NOUN|pescoço|g=m;cls=body|4
NOUN|ombro|g=m;cls=body|4
NOUN|nariz|g=m;pl=narizes;cls=body|3
NOUN|boca|g=f;cls=body|4
NOUN|corpo|g=m;cls=body|3
NOUN|dor|g=f;pl=dores;cls=feel;sem=body|8
NOUN|fome|g=f;cls=feel|8
NOUN|sede|g=f;cls=feel|8
NOUN|frio|g=m;cls=feel|7
NOUN|calor|g=m;cls=feel|7
NOUN|sono|g=m;cls=feel|7
NOUN|medo|g=m;cls=feel|6
NOUN|saudade|g=f;cls=feel|6
NOUN|vontade|g=f;cls=feel|5
NOUN|febre|g=f;cls=feel|5
NOUN|enjoo|g=m;cls=feel|4
NOUN|tontura|g=f;cls=feel|4
NOUN|coceira|g=f;cls=feel|4
NOUN|pressa|g=f;cls=feel|3
NOUN|preguiça|g=f;cls=feel|3
EXPR|falta de ar|as=NOUN;g=f;n=s;cls=feel|5
NOUN|casa|g=f;cls=place|8
NOUN|quarto|g=m;cls=place|6
NOUN|banheiro|g=m;cls=place|8
NOUN|cozinha|g=f;cls=place|5
NOUN|sala|g=f;cls=place|5
NOUN|cama|g=f;cls=place|7
NOUN|cadeira|g=f|5
NOUN|sofá|g=m|4
NOUN|janela|g=f;cls=open|5
NOUN|porta|g=f;cls=open|5
NOUN|hospital|g=m;pl=hospitais;cls=place|5
NOUN|médico|g=m;cls=person|7
NOUN|médica|g=f;cls=person|5
NOUN|rua|g=f;cls=place|4
NOUN|praia|g=f;cls=place|4
NOUN|igreja|g=f;cls=place|4
NOUN|mercado|g=m;cls=place|4
NOUN|escola|g=f;cls=place|4
NOUN|trabalho|g=m;cls=place|4
NOUN|jardim|g=m;pl=jardins;cls=place|4
NOUN|carro|g=m|4
NOUN|parque|g=m;cls=place|3
NOUN|farmácia|g=f;cls=place|4
NOUN|mãe|g=f;cls=person|8
NOUN|pai|g=m;cls=person|7
NOUN|filho|g=m;cls=person|6
NOUN|filha|g=f;cls=person|6
NOUN|irmão|g=m;pl=irmãos;cls=person|5
NOUN|irmã|g=f;cls=person|5
NOUN|avó|g=f;cls=person|4
NOUN|avô|g=m;cls=person|4
NOUN|esposa|g=f;cls=person|5
NOUN|marido|g=m;cls=person|5
NOUN|amigo|g=m;cls=person|5
NOUN|amiga|g=f;cls=person|5
NOUN|enfermeira|g=f;cls=person|5
NOUN|enfermeiro|g=m;cls=person|4
NOUN|cuidadora|g=f;cls=person|4
NOUN|cuidador|g=m;cls=person|4
NOUN|família|g=f;cls=person|5
NOUN|neto|g=m;cls=person|4
NOUN|neta|g=f;cls=person|4
NOUN|pessoa|g=f;cls=person|4
NOUN|criança|g=f;cls=person|3
NOUN|televisão|g=f;pl=televisões;cls=device,media|6
NOUN|música|g=f;cls=media|6
NOUN|celular|g=m;pl=celulares;cls=device|6
NOUN|telefone|g=m;cls=device|5
NOUN|livro|g=m;cls=media|4
NOUN|jornal|g=m;pl=jornais;cls=media|3
NOUN|óculos|g=m;n=p;cls=thing|5
NOUN|roupa|g=f;cls=thing|5
NOUN|sapato|g=m;cls=thing|4
NOUN|cobertor|g=m;pl=cobertores;cls=thing|5
NOUN|travesseiro|g=m;cls=thing|5
NOUN|toalha|g=f;cls=thing|4
NOUN|luz|g=f;pl=luzes;cls=device|6
NOUN|ventilador|g=m;pl=ventiladores;cls=device|5
NOUN|controle|g=m;cls=device|4
NOUN|carregador|g=m;pl=carregadores;cls=device|4
NOUN|fralda|g=f;cls=thing|4
EXPR|cadeira de rodas|as=NOUN;g=f;n=s;cls=thing|5
EXPR|copo de água|as=NOUN;g=m;n=s;cls=drink|7
EXPR|ar-condicionado|as=NOUN;g=m;n=s;cls=device|4
NOUN|banho|g=m|6
NOUN|filme|g=m;cls=media|5
NOUN|jogo|g=m;cls=media|4
NOUN|foto|g=f;cls=media|4
NOUN|dinheiro|g=m;cls=thing|4
NOUN|chave|g=f;cls=thing|3
NOUN|presente|g=m;cls=thing|3
NOUN|dia|g=m;cls=time|6
NOUN|noite|g=f;cls=time|5
NOUN|manhã|g=f;cls=time|4
NOUN|hora|g=f;cls=time|6
NOUN|minuto|g=m;cls=time|5
NOUN|semana|g=f;cls=time|4
NOUN|mês|g=m;pl=meses;cls=time|3
NOUN|ano|g=m;cls=time|3
EXPR|fim de semana|as=NOUN;g=m;n=s;cls=time|4
NOUN|aniversário|g=m;cls=time|4
NOUN|ajuda|g=f|7
NOUN|favor|g=m;pl=favores|4
NOUN|problema|g=m|5
NOUN|coisa|g=f|5
NOUN|notícia|g=f|4
NOUN|conversa|g=f|4
NOUN|passeio|g=m|4
NOUN|tempo|g=m|5
NOUN|vez|g=f;pl=vezes|4
NOUN|barulho|g=m|5
NOUN|silêncio|g=m|4
NOUN|xixi|g=m|5
NOUN|posição|g=f;pl=posições|5
NOUN|pergunta|g=f|4
NOUN|resposta|g=f|3

# ---- Adjetivos (forma masculina singular; feminino e plural gerados) -----------------
ADJ|cansado||8
ADJ|bom|f=boa;pl=bons;fpl=boas|7
ADJ|ruim|pl=ruins;fpl=ruins|6
ADJ|feliz|pl=felizes;fpl=felizes|7
ADJ|triste||7
ADJ|melhor|pl=melhores;fpl=melhores|6
ADJ|pior|pl=piores;fpl=piores|4
ADJ|cheio||4
ADJ|satisfeito||5
ADJ|doente||5
ADJ|enjoado||5
ADJ|nervoso||5
ADJ|preocupado||6
ADJ|ansioso||5
ADJ|calmo||4
ADJ|tranquilo||5
ADJ|confortável|pl=confortáveis;fpl=confortáveis|5
ADJ|desconfortável|pl=desconfortáveis;fpl=desconfortáveis|4
ADJ|quente||5
ADJ|gelado||5
ADJ|molhado||5
ADJ|sujo||4
ADJ|limpo||4
ADJ|pronto||5
ADJ|ocupado||4
ADJ|sozinho||5
ADJ|animado||4
ADJ|chateado||5
ADJ|irritado||4
ADJ|assustado||4
ADJ|bonito||5
ADJ|lindo||5
ADJ|gostoso||5
ADJ|grande|pl=grandes;fpl=grandes|4
ADJ|pequeno||4
ADJ|forte|pl=fortes;fpl=fortes|4
ADJ|fraco||5
ADJ|difícil|pl=difíceis;fpl=difíceis|4
ADJ|fácil|pl=fáceis;fpl=fáceis|4
ADJ|certo||5
ADJ|errado||5
ADJ|novo||4
ADJ|importante|pl=importantes;fpl=importantes|4
ADJ|acordado||4
ADJ|entediado||3
ADJ|grato||4
ADJ|confuso||4
ADJ|tonto||4
ADJ|frio||4

# ---- Frases completas (atalhos; o painel de frases continua disponível) ---------------
PHRASE|Tudo bem?|start=5.9|8
PHRASE|Pode repetir?|start=4.2|7
PHRASE|Estou bem.|start=4|6
PHRASE|Não sei.|start=3.8|6
PHRASE|Que horas são?|start=3.6|6
PHRASE|Espere um pouco, por favor.|start=3.4|6
PHRASE|Eu te amo.|start=3.6|6
PHRASE|Com licença.|start=2.5|4
PHRASE|Me ajude, por favor.|start=4.6|7
